package ws

import (
    "sync"

    "github.com/tyler-katsha/pulse-relay/internals/model"
    "github.com/coder/websocket"
)

type Hub struct {
    Clients map[*websocket.Conn]bool
    ClientsMu sync.Mutex
}
func (h *Hub) NewHub() *Hub {
    return &Hub{
        Clients: make(map[*websocket.Conn]bool),
    }
}

func (h *Hub) Register(tenantID string,conn websocket.Conn) {
    h.ClientsMu.Lock()
    defer h.ClientsMu.Unlock()
    h.Clients[conn] = true
}

func (h *Hub) Unregister(tenantID string, conn websocket.Conn) {

}

func (h *Hub) BroadcastToTenant(tenantID string, message model.DeliveryTelemetryMessage) {

}