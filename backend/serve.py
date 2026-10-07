"""Start the configured local API without migrating or seeding the database."""
import uvicorn
from config import APP_HOST, APP_PORT

if __name__ == "__main__":
    uvicorn.run("app:app", host=APP_HOST, port=APP_PORT)
