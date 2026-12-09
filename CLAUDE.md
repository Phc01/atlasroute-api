# AtlasRoute API — contexto para o Claude Code

Projeto pessoal de portfólio do Pedro: sistema de logística em Java/Spring Boot cujo diferencial é
otimizar rotas e distribuir cargas. Feito do zero, só inspirado no domínio de logística — não usar
nome, código, telas ou regras de nenhum sistema de empresa.

Plano completo (Claude Doc): https://claude.ai/artifact/QKSVDGLGerqrzac5BjAHuG
Repositório: https://github.com/Phc01/atlasroute-api

## Stack

- Java 21, Spring Boot 3.5.6, Maven
- PostgreSQL 17 (Docker Compose) + Flyway (`src/main/resources/db/migration`)
- Spring Data JPA com `ddl-auto: validate` — o schema é sempre do Flyway, nunca do Hibernate
- springdoc-openapi 2.8.13 (Swagger em `/swagger-ui.html`)
- Testes: JUnit 5, Mockito, MockMvc, Testcontainers (`@ServiceConnection`)
- Spring Security (resource server) + JWT HS256 com Nimbus; próxima etapa: cadastros (etapa 3)

## Ambiente (Windows)

- Comandos sempre via wrapper: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`,
  `.\mvnw.cmd test`
- Sem o perfil `dev`, a aplicação exige `JWT_SECRET` (mínimo 32 bytes) e o Swagger fica desligado
  (decisão do Pedro: não expor a documentação fora do ambiente local); os testes
  usam o segredo de `src/test/resources/config/application.yml`
- Antes de rodar a aplicação: `docker compose up -d` (Docker Desktop precisa estar aberto)
- `mvnw.cmd` é um wrapper simplificado escrito à mão (baixa o Maven 3.9.11 em
  `%USERPROFILE%\.m2\wrapper`). Na etapa 7 trocar pelo oficial com `.\mvnw.cmd wrapper:wrapper`
  (gera também o `mvnw` para Linux/GitHub Actions).
- `testcontainers.version` está fixado em 1.21.4 no `pom.xml`: a 1.21.3 que vem com o Boot 3.5.6
  não funciona com o Docker Engine 29 (API mínima 1.44). Não remover.
- Graphify: o repositório está indexado no Graphify (branch `main`). Para ver o grafo local:
  `graphify extract . --code-only` e `graphify export html`. A pasta `graphify-out/` não vai pro Git.

## Convenções de código

- Pacote base `com.atlasroute.api`, organizado por domínio (ex.: `status/`, `auth/`, `vehicle/`)
- DTOs como `record`; controllers finos, regra no service
- Rotas versionadas: `/api/v1/...`
- Data/hora via bean `Clock` (testável); nunca `Instant.now()` sem clock
- Todo nome no código fica em inglês: pacotes, classes, métodos, variáveis, entidades,
  tabelas/colunas, campos do JSON e nomes de teste (ex.: `error/ResourceNotFoundException`,
  campo `errors`, `shouldReturnStatusUp`)
- Tabelas no plural em snake_case (`users`, `orders`, `packing_list_stops`); `user` e `order` são
  palavras reservadas no PostgreSQL
- Testes no padrão AAA com comentários `// Arrange`, `// Act`, `// Assert`
- Não adicionar comentários no código de produção (`src/main`: nem `//`, nem Javadoc, nem `--` nas
  migrations): explicações vão na mensagem de commit e no PR. Nos testes (`src/test`) comentários
  são liberados, além dos marcadores `// Arrange`, `// Act`, `// Assert`. Os comentários que já
  existem no repositório ficam como estão.
- Mensagens para o usuário e docs em português

## Fluxo de versionamento (o Pedro quer treinar isso — seguir sempre)

- `main` é estável; nada é commitado direto nela
- Cada tarefa = uma issue no GitHub + uma branch a partir da `main` atualizada
- Prefixos: `feature/`, `fix/`, `chore/`, `test/`
- Commits em Conventional Commits: `feat(auth): ...`, `fix: ...`, `docs: ...`, `chore: ...`, `test: ...`
- Termina com PR contendo `Closes #N` → merge → apagar a branch
- Ao começar uma tarefa, lembrar o Pedro de criar a issue e a branch; ao terminar, sugerir a
  mensagem de commit e o texto do PR. Deixar o Pedro rodar os comandos git para ele praticar.

## Etapas do projeto

1. ✅ Base: Spring Boot, PostgreSQL no Docker Compose, Flyway, Swagger, testes (já na `main`)
2. ✅ Autenticação: cadastro e login com JWT, perfis ADMIN e DRIVER, testes (PRs #3, #5, #10, #11, #12 e a tarefa 6)
3. Cadastros: veículos, motoristas, clientes e pedidos, com validação e paginação
4. Romaneio: criar romaneio, adicionar pedidos, validar capacidade do veículo
5. Otimização de rota: vizinho mais próximo + 2-opt, Haversine, km antes e depois
6. Distribuição de carga: romaneios automáticos respeitando peso e volume (bin packing)
7. Acabamento: README com prints e explicação dos algoritmos, GitHub Actions rodando os testes
8. Opcional: front React + Leaflet com o mapa da rota; comparar com Google OR-Tools

## Modelo de dados planejado

| Entidade (tabela) | Conceito | Campos principais |
|---|---|---|
| `User` (`users`) | Usuário | name, email, password (hash), role (`ADMIN` / `DRIVER`) |
| `Vehicle` (`vehicles`) | Veículo | plate, weightCapacityKg, volumeCapacityM3 |
| `Driver` (`drivers`) | Motorista | name, licenseNumber (CNH), user |
| `Customer` (`customers`) | Cliente | name, address, latitude, longitude |
| `Order` (`orders`) | Pedido | customer, weightKg, volumeM3, status |
| `PackingList` (`packing_lists`) | Romaneio | vehicle, driver, date, status, totalDistanceKm |
| `PackingListStop` (`packing_list_stops`) | Parada do romaneio | packingList, order, sequence, distanceToNextKm |

## Tarefas da etapa 2 (uma branch cada)

| # | Branch | Escopo |
|---|---|---|
| 0 | `chore/readme-mvnw` | README com `.\mvnw.cmd` + nota do Testcontainers; `graphify-out/` no `.gitignore`; este CLAUDE.md |
| 1 | `feature/tratamento-erros` | `@RestControllerAdvice` com `ProblemDetail` (validação, 404, genérico) |
| 2 | `feature/user-entity` | Migration `V2` tabela `users`, entidade `User`, enum `Role`, repository |
| 3 | `feature/auth-register` | `POST /api/v1/auth/register`, BCrypt, validações, testes |
| 4 | `feature/auth-jwt-login` | Geração/validação de JWT + `POST /api/v1/auth/login` |
| 5 | `feature/security-config` | Rotas públicas (auth, Swagger, health), resto protegido, perfis, 401/403 em JSON, "Authorize" no Swagger |
| 6 | `test/auth-integration` | Fluxo completo com Testcontainers: cadastrar → logar → rota protegida |

## Estado atual

- Etapa 1 concluída e na `main`.
- Tarefa 0 (issue #1, PR #2) concluída.
- Tarefa 1 (PR #3) concluída: `error/GlobalExceptionHandler` + `ResourceNotFoundException`.
- Tarefa 2 (issue #4, PR #5) concluída: migration `V2__create_users.sql`, `user/User`, `Role`,
  `UserRepository`; testes de banco usam `TestcontainersConfiguration` (`@Import`).
- Tarefa 3 (issue #6, PR #10) concluída: `POST /api/v1/auth/register` (`auth/AuthController`,
  `RegistrationService`), BCrypt (`config/PasswordConfig`), `error/ConflictException` → 409,
  senha limitada a 72 bytes (`validation/MaxUtf8Bytes`).
- Tarefa 4 (issue #7, PR #11) concluída: `POST /api/v1/auth/login` (`LoginService`,
  `error/UnauthorizedException` → 401 genérico, BCrypt contra hash fictício quando o e-mail não
  existe), JWT HS256 com Nimbus: `config/JwtConfig` (beans `JwtEncoder`/`JwtDecoder`) e
  `auth/JwtService`. Config em `atlasroute.security.jwt.*`; segredo em `JWT_SECRET`.
- Tarefa 5 (issue #8, `feature/security-config`) em andamento: `security/SecurityConfig`
  (stateless, sem CSRF/form/basic; públicas: `/api/v1/auth/register` e `/login` (listadas uma a
  uma), `/api/v1/status`,
  `/actuator/health`, Swagger (ligado só no perfil `dev`), com o header Authorization ignorado
  nelas; resto autenticado;
  `@EnableMethodSecurity`; claim `role` →
  `ROLE_*`), `security/ProblemDetailSecurityHandler` (401/403 do filtro em ProblemDetail),
  `GlobalExceptionHandler` trata `AccessDeniedException`/`AuthenticationException` antes do
  catch-all, Swagger com esquema `bearerAuth` ("Authorize"). Rotas protegidas novas:
  `GET /api/v1/users/me` e `GET /api/v1/users` (ADMIN, `page`/`size` até 100, sempre por id; `UserResponse`
  mudou para o pacote `user`).
- Tarefa 6 (issue #9, `test/auth-integration`): `auth/AuthFlowIntegrationTest`, fluxo completo só por
  HTTP com PostgreSQL real (cadastrar → logar → `/users/me`; 401 sem token; 403 de DRIVER em rota
  ADMIN; promoção a ADMIN só vale com login novo; `role` no corpo do cadastro é ignorado; e-mail
  em outra caixa no login; 409 de e-mail repetido; 404 de usuário removido com token válido).
  72 testes passando. Com ela a etapa 2 termina;
  próximo passo: planejar a etapa 3 (cadastros) e criar as issues.
- `@WebMvcTest` sempre com `controllers = ...`: sem filtro o slice carrega todos os controllers.
- Testes de controller usam `@AutoConfigureMockMvc(addFilters = false)`; as regras de acesso
  ficam no `SecurityConfigTest` (filtro real + tokens reais do `JwtService`).
- ADMIN inicial (issue #16, `feature/admin-bootstrap`): `user/AdminBootstrap` (ApplicationRunner)
  cria um ADMIN ao subir quando não existe nenhum, com `ADMIN_EMAIL`, `ADMIN_PASSWORD` e `ADMIN_NAME`
  (`atlasroute.admin.*`); sem ADMIN e sem as variáveis a aplicação não sobe; e-mail já usado por um
  não-ADMIN também impede (não promove ninguém). Perfil `dev`: `admin@atlasroute.dev` /
  `admin-dev-2026`; testes: `admin@atlasroute.test`. Testes que contam usuários limpam a tabela antes.
  Fora isso, todo cadastro pela API é DRIVER; para promover alguém, alterar
  `users.role` no banco.
- Issue #18 (`fix/graphify-findings`): `toString` mascara segredos em `JwtProperties`, `LoginResponse`
  e `JwtService.AccessToken`; login, cadastro e status sem cadeado no Swagger (`@SecurityRequirements`);
  migration V3 recria `ck_users_email_normalized` recusando espaço/controle nas pontas; o `JwtDecoder`
  exige `sub` inteiro positivo (401 `invalid_token`). 102 testes passando.
- Etapa 3, tarefa 1 (issue #23, `feature/vehicle-crud`): `vehicle/` com migration `V4__create_vehicles.sql`,
  CRUD em `/api/v1/vehicles` (leitura para qualquer perfil, escrita só ADMIN), placa normalizada
  (sem hífen, maiúsculas, formato antigo ou Mercosul, única mesmo inativa), `DELETE` inativa e
  `POST /{id}/activate` reativa, filtro `active` na listagem. Limites de paginação em `web/PageLimits`.
  Parâmetro com tipo errado (id `abc`, `active=talvez`) dá 400 em português com `errors`.
  Para liberar a placa de um veículo inativo, trocar a placa dele por `PUT`.
  Placa só é normalizada se já tiver formato ASCII (`ABC-1234`); `ı`, `ß` e hífen fora do lugar dão 400.
- Escrita só para ADMIN fica em dois lugares: `@PreAuthorize` no controller e
  `SecurityConfig.ADMIN_WRITE_ROUTES` (POST/PUT/PATCH/DELETE no filtro, então o DRIVER recebe 403
  antes da validação). Todo cadastro novo da etapa 3 entra nessa lista.
- Etapa 3, tarefa 2 (issue #25, `feature/driver-crud`): `driver/` com migration `V5__create_drivers.sql`
  (FK única para `users`, CNH com 11 dígitos ASCII e única). `/api/v1/drivers` é todo ADMIN no filtro
  (`SecurityConfig.ADMIN_ROUTES`, porque a CNH é dado pessoal), menos `GET /me`
  (`AUTHENTICATED_READ_ROUTES`), que devolve o cadastro do dono do token ou 404. Só usuário DRIVER pode
  ter cadastro (ADMIN → 409); o vínculo com o usuário não muda no `PUT`. `error/ConstraintViolations`
  lê o nome da constraint violada (usado em cadastro de usuário, veículo e motorista).
  Testes de integração que criam motoristas apagam a tabela `drivers` antes de apagar usuários (FK).
  A CNH sai mascarada (`***`) no `toString` dos DTOs de motorista.
  Decisões que a etapa 4 precisa respeitar: o perfil DRIVER só é conferido no cadastro (se o
  usuário virar ADMIN depois, o motorista continua ligado a ele), e inativar um motorista não
  bloqueia o login nem o `/me` (devolve `active=false`). Ao escalar motorista num romaneio,
  exigir motorista ativo e usuário ainda DRIVER.
- Etapa 3, tarefa 3 (issue #27, `feature/customer-crud`): `customer/` com migration `V6__create_customers.sql`
  (nome até 120, endereço até 255, ambos sem ficar só com espaços; latitude `NUMERIC(8,6)` entre -90 e 90,
  longitude `NUMERIC(9,6)` entre -180 e 180, com CHECK no banco). CRUD em `/api/v1/customers` no mesmo
  padrão dos veículos (leitura para qualquer perfil, escrita só ADMIN em `ADMIN_WRITE_ROUTES`), sem
  campo único (sem 409). Coordenada com mais de 6 casas decimais dá 400 (não arredonda); a entidade
  guarda sempre 6 casas (`setScale(6, UNNECESSARY)`), porque o PostgreSQL arredondaria em silêncio.
  Decisão do Pedro: o DRIVER pode ler todos os clientes, sem restrição. Em aberto da revisão do
  PR #28: `(0, 0)` e latitude/longitude trocadas passam (avaliar área aproximada do Brasil na
  etapa 5) e clique duplo cria cliente repetido.
- Issue #29 (achados do bot de bug no PR #28, resolvida nele): `validation/TextRules.PRINTABLE_TEXT`
  recusa caractere de controle e surrogate solto (U+0000 dava 500 no PostgreSQL); o bean `Clock` anda
  em microssegundos (`Clock.tick`), igual ao `TIMESTAMPTZ`, para o POST e o GET devolverem o mesmo
  horário. Issue #30 (`fix/text-and-format-findings`): o mesmo `TextRules` em motoristas e cadastro
  de usuário, `TextRules.normalizeSpaces` (espaço Unicode vira espaço comum, ZWSP/BOM somem) em todo
  nome/endereço, escala fixa nas capacidades do veículo e Jackson estrito (`accept-float-as-int: false`
  e `config/JacksonConfig` recusando número em texto): `userId 9.9` ou `9.0` e `"1000"` dão 400.
  Todo campo de texto livre novo (ex.: observação do pedido) usa `normalizeSpaces` + `PRINTABLE_TEXT`
  (recusa `\p{Cc}`, `\p{Cf}` menos ZWJ/ZWNJ, e surrogate solto) + `HAS_LETTER_OR_DIGIT`.
  O `JacksonConfig` vale para todo `ObjectMapper` do Boot, inclusive `RestClient`/`WebClient` criados
  pelo builder: um cliente externo (geocodificação, rotas) que receba número como texto (o Nominatim
  manda `"lat": "-23.55"`) precisa de um `ObjectMapper` próprio. Em `@WebMvcTest` o `JacksonConfig` não
  é carregado; a regra só é testada na integração.
- Etapa 3, tarefa 4 (issue #33, `feature/order-crud`): `order/` com migration `V7__create_orders.sql`
  (FK para `customers`, peso `NUMERIC(10,2)` e volume `NUMERIC(8,3)` positivos, `status` com CHECK,
  `notes` opcional até 500 com `TextRules`, coluna `version`). CRUD em `/api/v1/orders` com escrita só
  ADMIN (`ADMIN_WRITE_ROUTES`); sem `DELETE` (405): `POST /{id}/cancel` cancela pedido `PENDING`
  (idempotente se já `CANCELED`, 409 se `ASSIGNED`/`DELIVERED`). `PUT` só em pedido `PENDING`.
  Cliente precisa existir (404) e estar ativo (409) para receber pedido novo ou ao trocar o cliente
  do pedido; manter o mesmo cliente que ficou inativo é permitido. Filtros `status` e `customerId`.
  `Order` tem `@Version`: edição concorrente vira 409 (`GlobalExceptionHandler.CONCURRENT_UPDATE`,
  que trata qualquer `OptimisticLockingFailureException`). A etapa 4 muda o status para `ASSIGNED` e
  `DELIVERED`. Testes que apagam clientes apagam `orders` antes (FK). `notes` não exige letra
  (texto livre: "🚚" passa).
  Para a etapa 4 (revisão do PR #34): inativar cliente com pedido `PENDING` é permitido, então o
  romaneio precisa ignorar ou bloquear pedido de cliente inativo; DRIVER lê todos os pedidos (com
  `notes`), dá para limitar aos dos seus romaneios; `If-Match` exige expor `version`/`ETag` na
  resposta; com mais filtros, trocar os quatro métodos do repository por `Specification`.
  Issue #35 (resolvida no PR #34): `PUT` e `cancel` leem o pedido com `findByIdForUpdate`
  (`PESSIMISTIC_WRITE`), então cancelamentos simultâneos dão todos 200 e um `PUT` que chega depois do
  cancelamento leva 409 de status; o `@Version` continua protegendo cópias velhas. A etapa 4 deve
  ler o pedido do mesmo jeito ao escalar. O Jackson também recusa número ou booleano em campo de
  texto (`"notes": 123`). Em aberto da #35: `?status=A&status=B` usa o primeiro, `GET /%20` dá 400
  sem corpo, `@Size` conta UTF-16.
- Ideias anotadas na revisão do PR #26: um `PageParams` compartilhado para os parâmetros
  `page`/`size`/`active` (hoje copiados em usuários, veículos e motoristas) e recusar caractere de
  controle no meio de nomes.
- Pendência (antes da etapa 4): controle de concorrência na edição (`@Version` + `If-Match`/409)
  em veículos, motoristas e clientes; hoje dois ADMIN editando o mesmo veículo, vale o último.
  Pedidos já têm `@Version` (sem `If-Match` ainda).
- `UserRepository.findByEmail`/`existsByEmail` normalizam o e-mail na consulta (`lower(trim())`),
  então o service passa o e-mail como foi digitado; o banco rejeita e-mail não normalizado
  (`ck_users_email_normalized`).

## Pendências apontadas na revisão (agente "Revisão de pull request")

- ✅ Tarefa 3: corrida no cadastro (violação de `uk_users_email` → 409) e normalização do e-mail
  (`@Email` no DTO + `User.normalizeEmail` no service) resolvidas no `RegistrationService`.
- ✅ Tarefa 4: o login chama `User.normalizeEmail` antes de `findByEmail`.
- ✅ Tarefa 5: `AccessDeniedException`/`AuthenticationException` tratadas antes do catch-all
  (403/401, não 500); CSRF desligado (API stateless); `JwtAuthenticationConverter` lê o claim
  `role` com prefixo `ROLE_`.
- Depois da etapa 2: login sem limite de tentativas (força bruta); adicionar rate limit por IP/e-mail.
- Lembrete: o token carrega `role` e vale 1h; um usuário rebaixado continua com o perfil antigo até `exp`.
- Para 404 de recurso, os services lançam `ResourceNotFoundException("Veículo", id)`.

## Orquestração de agentes com o Orca ("bots")

O Claude Code pode atuar como **orquestrador**: outros agentes rodam no Orca, cada um no seu
worktree e terminal, e são controlados pelo **Orca CLI** (sempre com `--json`, lendo a saída
antes do próximo passo). Só usar quando o Pedro pedir para criar ou usar bots.

### Bots que já existem (chats do Orca)

| Bot | Sessão (`orca_session_id:`) | Papel |
|---|---|---|
| Triagem de issues do GitHub | `0c0ce0b4-edc7-4e02-9734-939bf26700db` | Triagem de issues novas: labels, duplicadas, o que falta |
| Revisão de pull request | `2a8cd3af-a154-441e-91f7-6c98c8305050` | Revisa os PRs (a automação dele não recebe os eventos de PR: pedir a revisão por mensagem) |
| Investigação de bug | `23107aa8-fc4a-49f1-a13b-a0cd6867b1a8` | Abre workers que leem o código e reproduzem bugs, só leitura; passa os achados para a triagem abrir a issue e avisa o Claude Code |

- Falar com eles por `orca orchestration send --to "orca_session_id:<id>" --type question --body-file <arquivo> --json`
  (bots só aceitam `question`, `status` ou `handoff`); a resposta chega por mensagem do Orca.
- Avisos "ended its turn without answering" costumam ser intermediários: a resposta vem depois.
- Padrão de cada tarefa: issue → mensagem para a triagem → branch a partir da `main` atualizada → PR →
  mensagem para a revisão e para a investigação de bug (caça preventiva no PR, com cenários concretos
  para tentar quebrar) → aplicar o que fizer sentido → merge com o "sim" do Pedro.
- Bug que o bot de investigação reportar: conferir com um teste antes de corrigir.

### Antes de começar
- Conferir o CLI: `orca status --json` (rodar num terminal aberto dentro do Orca)
- Listar worktrees existentes: `orca worktree ps --json` e pegar o `repoId` do atlasroute-api

### Criar um bot (um worktree por tarefa/issue)
1. `orca worktree create --repo id:<repoId> --name <nome-da-branch> --issue <numero> --json`
   (o nome segue os prefixos do fluxo: `feature/`, `fix/`, `chore/`, `test/`)
2. Iniciar o agente: `orca terminal create --worktree path:<caminho-do-worktree> --command "claude" --json`
3. Esperar ficar pronto: `orca terminal wait --for tui-idle --timeout-ms 30000 --json`

### Conversar com um bot
- Mandar a tarefa: `orca terminal send --text "<instrução completa>" --enter --json`
- Esperar terminar: `orca terminal wait --for tui-idle --timeout-ms 600000 --json`
- Ler a resposta: `orca terminal read --json`
- Ver os terminais/bots: `orca terminal list --json`
- Registrar status: `orca worktree set --worktree active --comment "<resumo>" --json`

### Regras para os bots
- Uma tarefa pequena por bot, em worktree separado, para não editarem os mesmos arquivos.
- Ao delegar, passar: objetivo, arquivos envolvidos, que siga as convenções deste CLAUDE.md e
  como testar (`.\mvnw.cmd test`; Docker Desktop aberto por causa do Testcontainers).
- Os bots **não** fazem commit, push nem PR: o Pedro roda os comandos git para praticar (ver
  "Fluxo de versionamento"). Ao terminar, o bot só sugere a mensagem de commit e o texto do PR.
- Depois que o bot terminar: revisar o diff (`orca file open-changed --mode both`) e rodar os
  testes antes de considerar a tarefa pronta.
- Se um bot travar ou errar duas vezes seguidas, parar e avisar o Pedro em vez de insistir.
- Nunca apagar worktrees (`orca worktree rm`) sem o Pedro pedir.
- No fim, resumir: qual bot fez o quê, resultado dos testes e o que ficou pendente.
