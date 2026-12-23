from fastapi import FastAPI,HTTPException

app = fastapi()

@api.get("/health")
def health() -> string:
    return {"message": "OK"}
