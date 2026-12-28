package repository

import (
    "context"
    "database/sql"
    "fmt"
    "errors"
    "time"

    _ "github.com/jackc/pgx/v5/stdlib"
)

var (
    ErrNotFound = errors.New("record not found")
    ErrDuplicateIdempotencyKey = errors.New("duplicate idempotency key")
)

func NewPostgresPool(ctx context.Context,dsn string) (*sql.DB,error) {
    if dsn == "" {
        return nil,errors.New("postgres DSN is empty")
    }

    db,err := sql.Open("pgx",dsn)

    if err != nil {
        return nil, fmt.Errorf("open postgres connection: %w", err)
    }

    db.SetMaxIdleConns(10)
    db.SetMaxOpenConns(25)
    db.SetConnMaxLifetime(30 * time.Minute)
    db.SetConnMaxIdleTime(5 * time.Minute)

    pingCtx, cancel := context.WithTimeout(ctx,5 * time.Second)
    defer cancel()

    if err := db.PingContext(pingCtx); err != nil {
        _ = db.Close()
        return nil, fmt.Errorf("ping postgres: %w",err)
    }

    return db,nil
}