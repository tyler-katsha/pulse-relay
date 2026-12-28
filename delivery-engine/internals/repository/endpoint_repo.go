package repository

import (
	"context"
	"database/sql"
	"errors"
	"fmt"

	"github.com/tyler-katsha/pulse-relay/internals/worker"
)

type EndpointRepository struct {
    db *sql.DB
}

func NewEndpointRepository(db *sql.DB) *EndpointRepository {
    return &EndpointRepository{
        db: db,
    }
}

func (r *EndpointRepository) GetActiveByPublicID(ctx context.Context, publicID, tenantID string) (*worker.EndpointTarget, error) {

    query := `
        SELECT target_url, signing_secret, active
        FROM webhook_endpoints
        WHERE public_id = $1
        AND tenant_id = $2
        AND active = TRUE
    `

    var target worker.EndpointTarget
    err := r.db.QueryRowContext(ctx,query,publicID,tenantID).Scan(&target.TargetURL,&target.SigningSecret,&target.Active)

    if err != nil {
        if errors.Is(err,sql.ErrNoRows) {
            return nil, ErrNotFound
        }
        return nil, fmt.Errorf("query active endpoint %s: %w",publicID,err)
    }

    return &target,nil
}