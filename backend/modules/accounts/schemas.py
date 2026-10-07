from typing import Annotated, Literal
from pydantic import BaseModel, ConfigDict, Field, StringConstraints

Username = Annotated[str, StringConstraints(strip_whitespace=True, min_length=3, max_length=20)]

Password = Annotated[str, StringConstraints(min_length=6, max_length=128)]

DisplayName = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)]

class Input(BaseModel):
    model_config = ConfigDict(extra="forbid")

class Login(Input):
    username: Username
    password: Annotated[str, StringConstraints(min_length=1, max_length=128)]

class Register(Input):
    username: Username
    password: Password
    name: DisplayName | None = None

class AccountCreate(Register):
    role: Literal["admin", "user"] = "user"

class AccountUpdate(Input):
    name: DisplayName = Field(default=None)
    role: Literal["admin", "user"] = Field(default=None)
    password: Password | Literal[""] = ""

class PasswordChange(Input):
    oldPassword: Annotated[str, StringConstraints(min_length=1, max_length=128)]
    newPassword: Password
