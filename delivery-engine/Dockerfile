FROM golang:1.27-alpine AS builder
WORKDIR /src

COPY go.mod go.sum ./
RUN --mount=type=cache,target=/go/pkg/mod \
    go mod download \

COPY ..

RUN --mount=type=cache,target=/go/pkg/mod \
    --mount=type=cache,target=/root/.cache/go-build \
    CGO_ENABLED=0 GOOS=linux go build -trimpath -ldflags="-s w" -o /out/app ./cmd/app/main

FROM gcr.io/distroless/static-debain12:nonroot
COPY --from=builder /out/app app

EXPOSE 8081
USER nonroot:nonroot
ENTRYPOINT ["/app"]