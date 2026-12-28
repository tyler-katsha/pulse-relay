package worker

import (
    "crypto/hmac"
    "crypto/sha256"
    "encoding/hex"
    "fmt"
)

func SignPayload(secret, timestamp string, body []byte) string {
    mac := hmac.New(sha256.New,[]byte(secret))
    mac.Write([]byte(timestamp))
    mac.Write([]byte("."))
    mac.Write(body)

    return fmt.Sprintf("sha256=%s",hex.EncodeToString(mac.Sum(nil)))
}

func VerifySignature(secret, timestamp string, body []byte, signature string) bool {
    expected := SignPayload(secret,timestamp,body)
    return hmac.Equal([]byte(expected),[]byte(signature))
}