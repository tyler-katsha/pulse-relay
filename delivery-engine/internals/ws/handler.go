package ws

import (
	"context"
	"log"
	"net/http"
	"sync"

 	"github.com/tyler-katsha/pulse-relay/internals/model"
	"github.com/coder/websocket"
	"github.com/coder/websocket/wsjson"
)

var (
    clients = make(map[*websocket.Conn]bool)
    clientsMu sync.Mutex
)

func WsHandler(w http.ResponseWriter, r *http.Request) {
    conn,err := websocket.Accept(w,r,&websocket.AcceptOptions{
        InsecureSkipVerify: true,
    })

    if err != nil {
        log.Println("Upgrade error: ", err)
        return
    }

    registerClient(conn)

    defer removeClient(conn)

    for {
        _,_,err := conn.Read(r.Context())

        if err != nil {
            log.Println("Client disconnected: ",err)
            break
        }


    }
}

func registerClient(conn *websocket.Conn) {
    clientsMu.Lock()
    defer clientsMu.Unlock()
    clients[conn] = true
}

func BroadcastDeliveryTelemetryMessage(message model.EventIngestedMessage) {
    clientsMu.Lock()
    defer clientsMu.Unlock()

    for conn := range clients {
        go pushDeliveryTelemetryMessage(conn,message)
    }
}

func pushDeliveryTelemetryMessage(conn *websocket.Conn,message model.EventIngestedMessage) {
    if err := wsjson.Write(context.Background,conn,message); err != nil {
        log.Printf("Write error:",err)
    }
}

func removeClient(conn *websocket.Conn) {
    clientsMu.Lock()
    defer conn.CloseNow()
    delete(clients,conn)
    clientsMu.Unlock()
}

