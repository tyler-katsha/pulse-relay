package gateway

import (
    "net/http"
    "context"
	"encoding/base64"
	"errors"
	"fmt"
	"strings"

	"github.com/golang-jwt/jwt/v5"
)

type contextKey string

const tenantIDContextKey contextKey = "tenant_id"

type JwtValidator struct {
    secretKey []byte
}

func NewJwtValidator(base64Secret string) (*JwtValidator,error) {

    if strings.TrimSpace(base64Secret) == "" {
        return nil,errors.New("JWT secret key is empty")
    }

    decoded,err := base64.StdEncoding.DecodeString(base64Secret)

    if err != nil {
        return nil, fmt.Errorf("decode base64 jwt secret: %w",err)
    }
    return &JwtValidator{secretKey: decoded},nil
}
type AuthValidator struct {

}


func (v *JwtValidator) ValidateToken(tokenString string) (string,error) {

    token,err := jwt.Parse(tokenString, func(t *jwt.Token) (any,error) {
        if _, ok := t.Method.(*jwt.SigningMethodHMAC); !ok {
        			return nil, fmt.Errorf("unexpected signing method: %v", t.Header["alg"])
        		}
        		return v.secretKey, nil
    })

    if err != nil || !token.Valid {
    		return "", errors.New("invalid or expired token")
    	}

    	claims, ok := token.Claims.(jwt.MapClaims)
    	if !ok {
    		return "", errors.New("invalid token claims")
    	}

    	// Match the claim name your Spring Boot JwtHelper embeds (checks common names in order).
    	for _, key := range []string{"tenant_id", "tenantId", "publicId", "sub"} {
    		if raw, exists := claims[key]; exists {
    			if val, ok := raw.(string); ok && strings.TrimSpace(val) != "" {
    				return val, nil
    			}
    		}
    	}

    	return "", errors.New("tenant identifier claim missing from token")
}

func (v *JwtValidator) Middleware(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		authHeader := r.Header.Get("Authorization")
		if authHeader == "" || !strings.HasPrefix(authHeader, "Bearer ") {
			writeJSONError(w, http.StatusUnauthorized, "missing or invalid Authorization header")
			return
		}

		rawToken := strings.TrimSpace(strings.TrimPrefix(authHeader, "Bearer "))
		if rawToken == "" {
			writeJSONError(w, http.StatusUnauthorized, "empty bearer token")
			return
		}

		tenantID, err := v.ValidateToken(rawToken)
		if err != nil {
			writeJSONError(w, http.StatusUnauthorized, "invalid or expired token")
			return
		}

		ctx := context.WithValue(r.Context(), tenantIDContextKey, tenantID)
		next.ServeHTTP(w, r.WithContext(ctx))
	})
}

func TenantIDFromContext(ctx context.Context) (string, bool) {
	tenantID, ok := ctx.Value(tenantIDContextKey).(string)
	return tenantID, ok && tenantID != ""
}

func writeJSONError(w http.ResponseWriter, status int, message string) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_, _ = fmt.Fprintf(w, `{"message":%q}`, message)
}