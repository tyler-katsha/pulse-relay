package gateway

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"strings"
	"time"
    "fmt"

	"github.com/redis/go-redis/v9"
)

const (
    idempotencyHeader = "Idempotency-Key"
    inProgressMarker = "IN_PROGRESS"
    inProgressTTL = 30 * time.Second
    completedTTL = 24 * time.Second
    maxKeyLength = 128
)

type cachedResponse struct {
    Status int `json:"status"`
    ContentType string `json:"content_type"`
    Body []byte `json:"body"`
}

type IdempotencyMiddleware struct {
    redis *redis.Client
}

func NewIdempotencyMiddleware(rdb *redis.Client) *IdempotencyMiddleware {
    return &IdempotencyMiddleware{
        redis: rdb,
    }
}

func (m *IdempotencyMiddleware) RequireKey(next http.Handler) http.Handler {

    return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
        tenantID, ok := TenantIDFromContext(r.Context())

        if !ok {
            writeJSONError(w, http.StatusUnauthorized, "unauthenticated request")
            return
        }

        idemKey := strings.TrimSpace(r.Header.Get(idempotencyHeader))
        if idemKey == "" {
            writeJSONError(w, http.StatusBadRequest, "missing Idempotency-Key header")
            return
        }

        if len(idemKey) > maxKeyLength {
            writeJSONError(w, http.StatusBadRequest, "Idempotency-Key exceeds maximum length of 128 characters")
            return
        }

        redisKey := fmt.Sprintf("idempotency:%s:%s", tenantID, idemKey)

        acquired, err := m.redis.SetNX(r.Context(),redisKey,inProgressMarker, inProgressTTL).Result()

         if err != nil {
         	writeJSONError(w, http.StatusServiceUnavailable, "idempotency service temporarily unavailable")
         	return
         }

         if !acquired {
            m.handleExistingKey(w,r.Context(),redisKey)
            return
         }

         rec := &responseRecorder{
             ResponseWriter: w,
             statusCode: http.StatusOK,
             body: &bytes.Buffer{},
         }

         completed := false

         defer func() {
             if !completed {
                 _ = m.redis.Del(context.Background(),redisKey).Err()
             }
         }()

         next.ServeHTTP(rec,r)
         completed = true

         if rec.statusCode >= 200 && rec.statusCode < 300 {
             entry := cachedResponse{
                 Status: rec.statusCode,
                 ContentType: rec.Header().Get("Content-Type"),
                 Body: rec.body.Bytes(),
             }

             if payload, marshalErr := json.Marshal(entry); marshalErr == nil {
                 _ = m.redis.Set(context.Background(),redisKey,payload,completedTTL).Err()
             }
         } else {
             _ = m.redis.Del(context.Background(),redisKey).Err()
         }

    })

}

func (m *IdempotencyMiddleware) handleExistingKey(w http.ResponseWriter, ctx context.Context, redisKey string) {
    val, err := m.redis.Get(ctx,redisKey).Result();

    if err != nil {
        if errors.Is(err,redis.Nil) {
            writeJSONError(w,http.StatusConflict,"request state expired; please retry");
            return
        }
        writeJSONError(w, http.StatusServiceUnavailable, "idempotency service temporarily unavailable")
        return
    }

    if val == inProgressMarker {
        writeJSONError(w, http.StatusConflict, "a request with this Idempotency-Key is already in progress")
        return
    }

    var cached cachedResponse
    if err := json.Unmarshal([]byte(val),&cached); err != nil {
        writeJSONError(w, http.StatusInternalServerError, "corrupted idempotency cache entry")
        return
    }

    if cached.ContentType != "" {
        w.Header().Set("Content-Type",cached.ContentType)
    }

    w.Header().Set("X-Idempotent-Replayed","true")
    w.WriteHeader(cached.Status)
    _,_ = w.Write(cached.Body)

}

type responseRecorder struct {
    http.ResponseWriter
    statusCode int
    wroteHeader bool
    body *bytes.Buffer
}

func (rr *responseRecorder) WriteHeader(code int) {
    if !rr.wroteHeader {
        rr.statusCode = code
        rr.wroteHeader = true
        rr.ResponseWriter.WriteHeader(code)
    }
}

func (rr *responseRecorder) Write(b []byte) (int,error) {
    if !rr.wroteHeader {
        rr.WriteHeader(http.StatusOK)
    }

    rr.body.Write(b)
    return rr.ResponseWriter.Write(b)
}