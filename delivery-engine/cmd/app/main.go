package main

import (
	"context"
	"log"
	"time"

	"github.com/tyler-katsha/pulse-relay/internals/config"
)

func main() {
	cfg, err := config.Load()
	if err != nil {
		log.Fatalf("load config: %v", err)
	}

	startupCtx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	app, err := NewApplication(startupCtx, cfg)
	cancel()
	if err != nil {
		log.Fatalf("initialize delivery-engine: %v", err)
	}
	defer app.Close()

	if err := app.Run(); err != nil {
		log.Fatalf("delivery-engine fatal error: %v", err)
	}
}