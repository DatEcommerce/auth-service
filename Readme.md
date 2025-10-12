# Auth service

## Login flow

### Set up keycloak
- Create new realm and create new client with confident type and attach admin realm role for service accounts' role.
- Create two role: user, admin in Roles tag.
- After that we can use admin api for register new user and mapping role for new user.
- Register flow:
![register-flow image](src/main/resources/static/register-flow.jpg)
- Login flow:
![login-flow image](src/main/resources/static/login-flow.jpg)