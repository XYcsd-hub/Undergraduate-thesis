"""Application composition root. No domain rules or outbound requests here."""
from fastapi import FastAPI
from web.api import router as business_router
from modules.accounts.routes import router as accounts_router
from integrations.maps.proxy import router as maps_router
from web.lifecycle import lifespan
from web.errors import configure_error_handling

def create_app():
    application = FastAPI(title="Campus EV Management API", lifespan=lifespan)
    configure_error_handling(application)
    application.include_router(accounts_router)
    application.include_router(business_router)
    application.include_router(maps_router)
    return application
