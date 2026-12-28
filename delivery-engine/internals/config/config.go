package config

import (
	"errors"
	"fmt"
	"net"
	"net/url"
	"os"
	"strconv"
	"strings"
	"time"

	"github.com/joho/godotenv"
)

type Config struct {
	Port           string
	PostgresDSN    string
	RedisURL       string
	RabbitMQURL    string
	JWTSecretKey   string
	AllowedOrigins []string

	WorkerCount int
	MaxRetries  int
	HTTPTimeout time.Duration
	BaseBackoff time.Duration
	MaxBackoff  time.Duration
}

func Load() (*Config, error) {
	for _, path := range []string{
		"delivery-engine/.env",
		".env",
		"../.env",
		"../../.env",
		"../../../.env",
	} {
		_ = godotenv.Load(path)
	}

	jwtSecret := strings.TrimSpace(os.Getenv("JWT_SECRET_KEY"))
	if jwtSecret == "" {
		return nil, errors.New("JWT_SECRET_KEY is required")
	}

	redisURL := strings.TrimSpace(os.Getenv("REDIS_URL"))
	if redisURL == "" {
		return nil, errors.New("REDIS_URL is required")
	}

	dsn, err := buildPostgresDSN()
	if err != nil {
		return nil, err
	}

	origins := parseCSV(os.Getenv("ALLOWED_ORIGINS"))
	if len(origins) == 0 {
		if frontendURL := strings.TrimSpace(os.Getenv("APP_FRONTEND_URL")); frontendURL != "" {
			origins = []string{frontendURL}
		} else {
			origins = []string{"http://localhost:5173", "http://localhost:3000"}
		}
	}

	baseBackoff := time.Duration(getEnvInt("RETRY_BASE_BACKOFF_SEC", 2)) * time.Second
	maxBackoff := time.Duration(getEnvInt("RETRY_MAX_BACKOFF_SEC", 60)) * time.Second
	if maxBackoff < baseBackoff {
		maxBackoff = baseBackoff
	}

	return &Config{
		Port:           strings.TrimPrefix(getEnv("DELIVERY_ENGINE_PORT", "8081"), ":"),
		PostgresDSN:    dsn,
		RedisURL:       redisURL,
		RabbitMQURL:    buildRabbitMQURL(),
		JWTSecretKey:   jwtSecret,
		AllowedOrigins: origins,
		WorkerCount:    getEnvInt("WORKER_COUNT", 10),
		MaxRetries:     getEnvInt("MAX_RETRIES", 5),
		HTTPTimeout:    time.Duration(getEnvInt("DELIVERY_HTTP_TIMEOUT_SEC", 10)) * time.Second,
		BaseBackoff:    baseBackoff,
		MaxBackoff:     maxBackoff,
	}, nil
}

func (c *Config) WSOriginPatterns() []string {
	patterns := make([]string, 0, len(c.AllowedOrigins))
	for _, origin := range c.AllowedOrigins {
		if u, err := url.Parse(origin); err == nil && u.Host != "" {
			patterns = append(patterns, u.Host)
		} else if origin != "" {
			patterns = append(patterns, origin)
		}
	}
	return patterns
}

func buildPostgresDSN() (string, error) {
	raw := strings.TrimSpace(os.Getenv("POSTGRES_DSN"))
	if raw == "" {
		raw = strings.TrimSpace(os.Getenv("JDBC_URL"))
	}
	if raw == "" {
		return "", errors.New("POSTGRES_DSN or JDBC_URL is required")
	}

	trimmed := strings.TrimPrefix(raw, "jdbc:")
	u, err := url.Parse(trimmed)
	if err != nil {
		return "", fmt.Errorf("parse postgres URL: %w", err)
	}
	if u.Scheme != "postgres" && u.Scheme != "postgresql" {
		return "", fmt.Errorf("invalid postgres URL scheme %q (expected postgres or postgresql)", u.Scheme)
	}
	if u.Host == "" {
		return "", errors.New("invalid postgres URL: missing host")
	}

	user := strings.TrimSpace(os.Getenv("JDBC_USER"))
	pass := os.Getenv("JDBC_PASS")
	if u.User == nil && user != "" {
		u.User = url.UserPassword(user, pass)
	}

	q := u.Query()
	if q.Get("sslmode") == "" {
		q.Set("sslmode", getEnv("POSTGRES_SSLMODE", "disable"))
		u.RawQuery = q.Encode()
	}

	return u.String(), nil
}

func buildRabbitMQURL() string {
	if raw := strings.TrimSpace(os.Getenv("RABBITMQ_URL")); raw != "" {
		return raw
	}

	user := getEnv("BROKER_USER", "guest")
	pass := getEnv("BROKER_PASS", "guest")
	host := getEnv("BROKER_HOST", "localhost")
	port := getEnv("BROKER_PORT", "5672")

	u := &url.URL{
		Scheme: "amqp",
		User:   url.UserPassword(user, pass),
		Host:   net.JoinHostPort(host, port),
		Path:   "/",
	}
	return u.String()
}

func getEnv(key, fallback string) string {
	if val := strings.TrimSpace(os.Getenv(key)); val != "" {
		return val
	}
	return fallback
}

func getEnvInt(key string, fallback int) int {
	raw := strings.TrimSpace(os.Getenv(key))
	if raw == "" {
		return fallback
	}
	val, err := strconv.Atoi(raw)
	if err != nil || val <= 0 {
		return fallback
	}
	return val
}

func parseCSV(raw string) []string {
	if strings.TrimSpace(raw) == "" {
		return nil
	}
	parts := strings.Split(raw, ",")
	out := make([]string, 0, len(parts))
	for _, p := range parts {
		if trimmed := strings.TrimSpace(p); trimmed != "" {
			out = append(out, trimmed)
		}
	}
	return out
}