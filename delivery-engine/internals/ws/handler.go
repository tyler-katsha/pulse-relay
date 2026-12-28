package ws

import (
	"context"
	"errors"
	"log"
	"net/http"
	"time"

	"github.com/coder/websocket"
)

const (
    pingInterval = 30 * time.Second
    pingTimeout = 5 * time.Second
    maxReadBytes = 4096 // Dashboard sockets are mostly server-push; cap inbound frames
)

type TokenValidator func(token string) (tenantID string, err error)

type Handler struct {
    hub *Hub
    validateToken TokenValidator
    originalPatterns []string
}

// Pass originPatterns such as []string{"localhost:5173", "localhost:3000"} for dev CORS.
func NewHandler(hub *Hub, validateToken TokenValidator, originPatterns []string) *Handler {
    return &Handler{
        hub: hub,
        validateToken: validateToken,
        originalPatterns: originPatterns,
    }
}
func (h *Handler) HandleWebSocket(w http.ResponseWriter, r *http.Request) {
    token := r.URL.Query().Get("token")

    if token == "" {
        http.Error(w,`{"message":"missing token query parameter"}`,http.StatusBadRequest)
        return
    }

    tenantID, err := h.validateToken(token)

    if err != nil || tenantID == "" {
        http.Error(w, `{"message":"invalid or expired token"}`, http.StatusUnauthorized)
        return
    }

    conn,err := websocket.Accept(w,r,&websocket.AcceptOptions{
        OriginPatterns: h.originalPatterns,
    })

    if err != nil {
        log.Printf("ws: upgrade failed (tenant=%s): %v", tenantID, err)
        return
    }


    conn.SetReadLimit(maxReadBytes)

    client := NewClient(conn)
    h.hub.Register(tenantID,client)

    defer h.hub.Unregister(tenantID,client)

    ctx, cancel := context.WithCancel(r.Context())

    defer cancel()

    go func(){
        defer cancel()
        client.WritePump(ctx)
    }()

    go func() {
        defer cancel()
        h.pingLoop(ctx,conn)
    }()

    h.readLoop(ctx,conn,tenantID)


}

func (h *Handler) readLoop(ctx context.Context,conn *websocket.Conn,tenantID string) {
    for {
        _,_,err := conn.Read(ctx)

        if err != nil {
            status := websocket.CloseStatus(err)
            if status != websocket.StatusNormalClosure && status != websocket.StatusGoingAway && errors.Is(err,context.Canceled) {
                log.Printf("ws: read closed unexpectedly (tenant=%s): %v", tenantID, err)
            }
            return
        }
    }
}

func (h *Handler) pingLoop(ctx context.Context,conn *websocket.Conn) {
    ticker := time.NewTicker(pingInterval)
    defer ticker.Stop()

    for {
        select {
            case <-ctx.Done():
                return
            case <-ticker.C:
                pingCtx,cancel := context.WithCancel(ctx)

                err := conn.Ping(pingCtx)
                cancel()
                if err != nil {
                    return
                }

        }
    }
}



