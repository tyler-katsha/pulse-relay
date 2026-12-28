package ws

import (
	"context"
	"encoding/json"
    "log"
	"sync"
	"time"

	"github.com/coder/websocket"
)

const (
    sendBufferSize = 64
    writeTimeout = 5 * time.Second
)

type Client struct {
    conn *websocket.Conn
    send chan []byte
}

func NewClient(conn *websocket.Conn) *Client {
    return &Client {
        conn: conn,
        send: make(chan []byte,sendBufferSize),
    }
}

func (c *Client) WritePump(ctx context.Context) {
    for {
        select {
            case <-ctx.Done():
                return
            case msg,ok := <-c.send:
                if !ok {
                    return
                }
                writeCtx, cancel := context.WithTimeout(ctx,writeTimeout)
                err := c.conn.Write(writeCtx,websocket.MessageText,msg)
                cancel()
                if err != nil {
                    return
                }
        }
    }
}
type Hub struct {
    clients map[string]map[*Client]struct{}
    mu sync.RWMutex
}

func NewHub() *Hub {
    return &Hub{
        clients: make(map[string]map[*Client]struct{}),
    }
}

func (h *Hub) Register(tenantID string,client *Client) {
    h.mu.Lock()
    defer h.mu.Unlock()

    if _, exists := h.clients[tenantID]; !exists {
        h.clients[tenantID] = make(map[*Client]struct{})
    }
    h.clients[tenantID][client] = struct{}{}
    log.Printf("ws: registered client for tenant=%q (total=%d)", tenantID, len(h.clients[tenantID]))
}

func (h *Hub) Unregister(tenantID string, client *Client) {
    h.mu.Lock()
    defer h.mu.Unlock()
    defer client.conn.CloseNow()

    tenantClients, exists := h.clients[tenantID]

    if !exists {
        return
    }

    if _,ok := tenantClients[client]; ok {
        delete(tenantClients,client)
        close(client.send)
    }

    if len(tenantClients) == 0 {
        delete(h.clients,tenantID)
    }


}
func (h *Hub) BroadcastToTenant(tenantID string, message any) error {
	payload, err := json.Marshal(message)
	if err != nil {
		return err
	}

	h.mu.RLock()
	defer h.mu.RUnlock()

	tenantClients, exists := h.clients[tenantID]
	if !exists || len(tenantClients) == 0 {
		log.Printf("ws: no connected clients for tenant=%q", tenantID)
		return nil
	}

	for client := range tenantClients {
		select {
		case client.send <- payload:
		default:
			log.Printf("ws: dropping message for slow client (tenant=%s)", tenantID)
		}
	}
	return nil
}