# AtlasRoute API

Sistema de logística em Java/Spring Boot com otimização de rotas e distribuição de cargas.

## Stack

- Java 21, Spring Boot 3.5
- PostgreSQL 17 + Flyway
- Swagger / OpenAPI (springdoc)
- JUnit 5, Testcontainers

## Como rodar

Pré-requisitos: JDK 21 e Docker Desktop (aberto). Não precisa instalar o Maven: o `mvnw.cmd`
baixa o Maven 3.9.11 em `%USERPROFILE%\.m2\wrapper` na primeira execução.

```powershell
# 1. sobe o banco
docker compose up -d

# 2. sobe a API com o perfil dev (traz um segredo de JWT só para uso local)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Fora do perfil `dev`, a variável `JWT_SECRET` é obrigatória (mínimo 32 bytes) e a API não sobe sem
ela. Para gerar um segredo: `openssl rand -base64 48`.

### Usuário ADMIN inicial

Ao subir, se não existir nenhum ADMIN, a API cria um com estas variáveis:

| Variável | Obrigatória | Observação |
|---|---|---|
| `ADMIN_EMAIL` | sim (enquanto não houver ADMIN) | e-mail do ADMIN |
| `ADMIN_PASSWORD` | sim (enquanto não houver ADMIN) | mínimo 8 caracteres, máximo 72 bytes |
| `ADMIN_NAME` | não | padrão "Administrador" |

Sem ADMIN no banco e sem essas variáveis, a API não sobe. Se já existir um ADMIN, nada muda (subir de
novo não troca a senha). No perfil `dev` o ADMIN padrão é `admin@atlasroute.dev` / `admin-dev-2026`,
só para uso local.

Depois que o ADMIN existir, `ADMIN_PASSWORD` deixa de ser usada: tire-a do ambiente. Para trocar a
senha do ADMIN, gere um hash BCrypt da senha nova e atualize `users.password_hash` no banco.

- Swagger (só no perfil `dev`; fora dele fica desligado): http://localhost:8080/swagger-ui.html.
  Faça login em `POST /api/v1/auth/login` e cole o `accessToken` em "Authorize".
- Status: http://localhost:8080/api/v1/status
- Health: http://localhost:8080/actuator/health

## Testes

```powershell
.\mvnw.cmd test
```

Os testes de integração usam Testcontainers e precisam do Docker Desktop rodando.

> **Nota sobre o Testcontainers:** a versão está fixada em `1.21.4` no `pom.xml`
> (`testcontainers.version`). A `1.21.3`, que vem com o Spring Boot 3.5.6, não funciona com o
> Docker Engine 29, que exige a API 1.44 ou mais nova. Não remova essa propriedade.
