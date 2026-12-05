# SquadVault

**SquadVault** é um aplicativo Android em Kotlin + Jetpack Compose para grupos de amigos e famílias compartilharem contas de jogos (Steam, PlayStation, Xbox, Nintendo Switch e mais), gerenciarem filas de uso, dividirem compras em vaquinha com Pix, acompanharem promoções e conversarem em tempo real — tudo com arquitetura serverless gratuita (Firebase + Cloudflare Workers).

---

## Funcionalidades

### Contas Compartilhadas & Fila Organizada
- **Check-in / Check-out em tempo real:** Veja quem está usando cada conta compartilhada, quantos slots online estão livres e entre automaticamente na fila FIFO.
- **Regras por plataforma:** Perfis configuráveis (Steam Family, PSN Primária/Secundária, Xbox Home, Switch e customizados), incluindo opção de bypass offline.
- **2FA Privado:** Solicite o código de verificação (Steam Guard / 2FA) diretamente ao dono da conta — os códigos trafegam em documentos privados legíveis apenas pelo solicitante e pelo dono da conta.
- **Cutucão (Nudge):** Envie um alerta rápido para lembrar quem está na conta que há pessoas esperando na fila.

### Catálogo de Jogos & Inteligência de Dados
- **Catálogo unificado:** Busca integrada via Twitch IGDB (capas HD, gêneros, plataformas, co-op e ano) enriquecida com preços/descontos ao vivo da Steam e sincronização da biblioteca Steam.
- **Progresso do grupo:** Registre status (Jogando, Zerado, Platinado, Backlog, Pausado), horas jogadas e notas individuais.
- **Insights do jogo:**
  - Jogadores online agora na Steam.
  - Histórico de menor preço e oferta atual via IsThereAnyDeal (ITAD).
  - Tempo médio para zerar (História principal / 100%) via IGDB.

### Wishlist & Radar de Promoções
- **Wishlist pessoal e da família:** Crie listas de desejos, vote nos próximos jogos do grupo e defina alertas de preço-alvo.
- **Radar automático em segundo plano (WorkManager):** A cada 6 horas, o app verifica promoções da Steam para itens PC/Steam da wishlist usando apenas o cache local (zero leituras no Firestore e zero chamadas ao Cloudflare Worker) e dispara notificação local quando há desconto relevante.

### Vaquinha, Assinaturas & Pix
- **Vaquinhas de jogos:** Abra uma vaquinha para comprar um jogo em conjunto, dividindo **igualmente** ou por **porcentagem personalizada**. Ao finalizar a compra, o jogo pode ir direto para o catálogo do grupo.
- **Assinaturas recorrentes:** Controle mensalidades (Game Pass, PS Plus, Nintendo Switch Online, etc.) e saldos entre membros.
- **Pagamento via Pix EMV:** Geração automática de **QR Code Pix** e código **Copia e Cola** usando a chave Pix cadastrada no perfil de quem deve receber.

### Agenda Co-op, Ranking & Chat
- **Agenda Co-op & Reservas:** Agende sessões de jogatina com confirmação de presença (RSVP) e reserve horários em contas disputadas.
- **Ranking, Conquistas & Wrapped:** Pontuação do squad, badges automáticas e retrospectiva de jogos zerados/horas jogadas.
- **Chat da Família:** Mensageiro em tempo real com menções (`@membro`), tags de spoiler ocultável, reações e espelhamento opcional de eventos via **Webhook do Discord**.

### Experiência & Extras
- **Notificações Push (FCM):** Alertas em tempo real para chat, cutucões e pedidos/respostas de 2FA, com controle granular por categoria nas configurações.
- **Widgets na tela inicial (Glance):** Visualize rapidamente o status das contas e da fila sem abrir o app.
- **6 Temas visuais** + suporte a Material You (Dynamic Color) e modo claro/escuro.
- **Atualização in-app via GitHub Releases:** Verifica automaticamente se existe um APK mais novo publicado nas Releases do repositório.

---

## Arquitetura do Projeto

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                         Android App (Kotlin)                            │
│  Jetpack Compose (M3) • MVVM (StateFlow) • Navigation Compose • Glance  │
│  Credential Manager (Google Sign-In) • DataStore • WorkManager • FCM    │
└───────────────┬──────────────────────────────────────┬──────────────────┘
                │                                      │
                │ SDK (Auth + Real-time Snapshots)     │ HTTPS + Bearer Firebase ID Token
                ▼                                      ▼
┌────────────────────────────────────┐   ┌──────────────────────────────────────────┐
│        Firebase (Spark Free)       │   │     Cloudflare Worker (Proxy Seguro)     │
│  • Authentication (Google)         │   │  • Valida JWT do Firebase (JWKS RS256)   │
│  • Cloud Firestore + Rules Zero-   │   │  • Guarda TODAS as API Keys em Secrets   │
│    Trust (isolamento por família)  │   │  • Edge Cache por provedor               │
│  • Cloud Messaging (FCM v1)        │   │  • Rate limit em POST /notify            │
└────────────────────────────────────┘   └──────┬──────────┬──────────┬─────────────┘
                                                │          │          │
                                                ▼          ▼          ▼
                                          Steam Web API   IGDB      ITAD
                                            & FCM v1    (7d/14d)    (6h)
```

### Estrutura de Pastas

```text
├── app/
│   ├── build.gradle.kts                 # Configuração Gradle, Secrets plugin, assinaturas
│   └── src/main/java/com/example/
│       ├── data/
│       │   ├── model/                   # Modelos de domínio (Family, Account, Game, Wishlist, Chat...)
│       │   ├── remote/                  # Clientes HTTP (Worker proxy, Discord Webhook, GitHub Releases)
│       │   ├── repository/              # Repositórios Firestore (Core, Family, Catalog, Social, Finance)
│       │   └── preferences/             # DataStore (Tema, notificações, família ativa)
│       ├── notifications/               # FCM Service, canais, PushNotifyClient, WishlistPromoWorker
│       ├── ui/                          # Telas Compose, Onboarding+Login, Modais, Tema M3
│       ├── viewmodel/                   # SquadVaultViewModel + estados imutáveis
│       └── widget/                      # Widgets Android (Jetpack Glance)
├── cloudflare-worker/
│   ├── worker.js                        # Proxy de APIs + verificador JWT + disparador FCM v1
│   └── wrangler.toml                    # Configuração e variáveis públicas do Worker
├── .github/workflows/
│   └── android-build-release.yml        # CI/CD: testes unitários, APK versionado e GitHub Releases
├── firestore.rules                      # Regras de segurança Zero-Trust do Firestore
├── firestore.test.js                    # Suíte de testes automatizados das regras Firestore
└── .env.example                         # Variáveis públicas do build Android (URL do Worker e Repo)
```

---

## Segurança e Controle de Cotas

### Proteções de Segurança
- **Zero segredos no APK:** Nenhuma chave de API (`STEAM_API_KEY`, `TWITCH_CLIENT_ID`, `TWITCH_CLIENT_SECRET`, `ITAD_API_KEY`, `FIREBASE_SERVICE_ACCOUNT_JSON`) fica no app Android ou Windows. Todas vivem exclusivamente nos **Secrets do Cloudflare Worker**.
- **Autenticação obrigatória no Worker:** Rotas de APIs externas (`/igdb/search`, `/game/insights`, `/itad/prices`, `/igdb/time-to-beat`), `/steam/recent`, `/steam/owned` e `/notify` exigem um Firebase ID Token válido (assinatura RS256 validada via chaves públicas do Google).
- **Regras Zero-Trust no Firestore (`firestore.rules`):**
  - Nenhum dado de família pode ser lido por quem não está em `memberUids`.
  - Membros comuns só podem alterar a própria entrada em `memberProfiles` (impede adulteração da chave Pix ou do papel de outros membros).
  - Códigos 2FA só podem ser lidos pelo solicitante (`requesterUid`) e pelo dono da conta (`ownerUid`).
  - Tokens FCM ficam em `users/{uid}` (leitura/escrita exclusiva do próprio usuário); o Worker os lê no servidor via Service Account.
- **Proteção contra abuso:** `POST /notify` aplica limite de taxa por usuário autenticado (25 envios/min), limita o payload a 4 KB, valida participação real na família no servidor e omite CORS permissivo em rotas autenticadas.
- **Webhooks do Discord validados:** O cliente aceita estritamente `https://discord.com/api/webhooks/...` e `https://discordapp.com/api/webhooks/...`.

### Consumo de Cotas (Plano Gratuito)

| Serviço | Cota Gratuita | Proteção Aplicada no SquadVault |
|---|---|---|
| **Cloudflare Workers** | 100.000 req/dia | Debounce de 500ms na busca + cache em memória no app (15 min) + Edge Cache no Worker |
| **IGDB / Twitch API** | 4 req/s (ilimitado/mês) | Edge Cache de **7 dias** na busca (`/igdb/search`) e **14 dias** no tempo para zerar + cache de token OAuth por até 12h + bloqueio por Firebase Auth (`REQUIRE_AUTH_FOR_GAME_API = "true"`) |
| **IsThereAnyDeal (ITAD)** | Limite por app | Edge Cache independente de **6 horas** (mesmo quando Steam Live Players atualiza a cada 5 min) |
| **Steam Public Store** | Sem chave / grátis | `WishlistPromoWorker` roda apenas 4x/dia (a cada 6h) direto do celular, sem gastar Worker ou Firestore |
| **Firebase Firestore** | 50k leituras / 20k escritas por dia | Listeners pausam 5s após o app ir para segundo plano (`SharingStarted.WhileSubscribed(5000)`) |
| **Firebase Cloud Messaging** | Gratuito e ilimitado | Sem custo no plano Spark |

> Para grupos de 5 a 20 amigos, o consumo diário típico fica abaixo de **5% a 10%** das cotas gratuitas.

---

## Como Hostear o Seu Próprio SquadVault (Self-Hosting)

Você pode subir sua própria instância 100% gratuita em cerca de 15 minutos seguindo os 3 passos abaixo.

### Pré-requisitos
- Conta no [Firebase Console](https://console.firebase.google.com/) (plano Spark gratuito — não exige cartão).
- Conta na [Cloudflare](https://dash.cloudflare.com/) (Workers gratuito).
- Chaves gratuitas das APIs desejadas:
  - **Obrigatórias:** [Steam Web API Key](https://steamcommunity.com/dev/apikey) e [Twitch Developer App (IGDB)](https://dev.twitch.tv/console/apps) (`TWITCH_CLIENT_ID` e `TWITCH_CLIENT_SECRET`).
  - **Opcionais (Insights):** [IsThereAnyDeal API Key](https://isthereanydeal.com/apps/my/).
- JDK 21 e Android SDK (ou apenas uma conta no GitHub para compilar via GitHub Actions).

---

### Passo 1: Configurar o Firebase

1. Crie um novo projeto no **Firebase Console**.
2. **Authentication:**
   - Ative o provedor **Google** em *Authentication → Sign-in method*.
3. **Cloud Firestore:**
   - Crie o banco Firestore em modo de produção (use o banco `(default)` ou anote o `Database ID` se criar um banco nomeado).
   - Publique as regras do arquivo `firestore.rules` (via console ou `firebase deploy --only firestore:rules`).
4. **App Android:**
   - Adicione um aplicativo Android usando o `applicationId` definido em `app/build.gradle.kts` (padrão: `com.aistudio.squadvault.k7m2px` — você pode alterar para o seu pacote).
   - Cadastre as impressões digitais **SHA-1** e **SHA-256** da sua keystore (essencial para o Login com Google funcionar!).
   - Baixe o arquivo `google-services.json` e coloque em `app/google-services.json`.
   - Em `app/src/main/res/values/firebase_applet_config.xml` (ou se estiver usando o banco `(default)`), ajuste o `firestore_database_id` para corresponder ao seu banco.
5. **Conta de Serviço para Push Notifications (FCM):**
   - Em *Configurações do Projeto → Contas de serviço*, clique em **Gerar nova chave privada** (baixe o JSON). Você vai colar o conteúdo desse JSON no Cloudflare Worker no Passo 2.

---

### Passo 2: Subir o Cloudflare Worker

Você pode fazer o deploy pelo terminal com Wrangler ou colando `cloudflare-worker/worker.js` diretamente no painel da Cloudflare.

#### Opção A: Via CLI (Wrangler)
```bash
cd cloudflare-worker
npx wrangler login
```

Edite `cloudflare-worker/wrangler.toml` com os IDs do seu projeto Firebase:
```toml
name = "squadvault-steam-proxy"
main = "worker.js"
compatibility_date = "2026-01-01"

[vars]
FIREBASE_PROJECT_ID = "seu-firebase-project-id"
FIRESTORE_DATABASE_ID = "(default)" # ou o ID do seu banco Firestore
REQUIRE_AUTH_FOR_GAME_API = "true"
```

Configure os **Secrets** (eles ficam criptografados na Cloudflare e nunca vão para o Git):
```bash
npx wrangler secret put STEAM_API_KEY
npx wrangler secret put TWITCH_CLIENT_ID              # obrigatório para busca IGDB e tempo para zerar
npx wrangler secret put TWITCH_CLIENT_SECRET          # obrigatório para busca IGDB e tempo para zerar
npx wrangler secret put ITAD_API_KEY                  # opcional (histórico de preços)
npx wrangler secret put FIREBASE_SERVICE_ACCOUNT_JSON # opcional (push FCM) - cole o JSON minificado em 1 linha
```

Faça o deploy:
```bash
npx wrangler deploy
```

#### Opção B: Pelo Painel Web da Cloudflare
1. Acesse *Workers & Pages → Create Worker*.
2. Cole o conteúdo de `cloudflare-worker/worker.js` e clique em **Deploy**.
3. Vá em *Settings → Variables and Secrets* e adicione:
   - **Plaintext Variables:** `FIREBASE_PROJECT_ID`, `FIRESTORE_DATABASE_ID`, `REQUIRE_AUTH_FOR_GAME_API` (`true`).
   - **Encrypted Secrets:** `STEAM_API_KEY`, `TWITCH_CLIENT_ID`, `TWITCH_CLIENT_SECRET` (e os opcionais `ITAD_API_KEY`, `FIREBASE_SERVICE_ACCOUNT_JSON`).

#### Verificação do Worker
Abra no navegador:
```text
https://<seu-worker>.workers.dev/health
```
Você deverá ver um JSON confirmando quais módulos estão ativos (`igdbEnabled`, `igdbSearchEnabled`, `itadEnabled`, `pushNotifyEnabled`).

---

### Passo 3: Compilar o APK (Local ou via GitHub Actions)

#### Opção A: Build Automático no GitHub Actions (Recomendado)
O repositório já inclui `.github/workflows/android-build-release.yml`, que roda testes unitários, gera o APK versionado e publica automaticamente uma **GitHub Release** sempre que você der push de uma tag `v*` (ex: `v1.0.0`).

1. Em *Settings → Secrets and variables → Actions → Variables*, adicione:
   - `STEAM_PROXY_URL`: `https://<seu-worker>.workers.dev`
2. Em *Settings → Secrets and variables → Actions → Secrets*, adicione:
   - `GOOGLE_SERVICES_JSON_BASE64`: seu `app/google-services.json` codificado em Base64 (`base64 -w 0 app/google-services.json`).
   - `DEBUG_KEYSTORE_BASE64`: sua keystore de desenvolvimento em Base64 (mantém o mesmo SHA-1 e permite atualizar o app por cima sem desinstalar).
   - *(Opcional para Release/Play Store)*: `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`.
3. Dispare o workflow manualmente (*Actions → Run workflow*) ou crie uma tag:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

#### Opção B: Build Local
1. Copie `.env.example` para `.env` e preencha:
   ```dotenv
   STEAM_PROXY_URL=https://<seu-worker>.workers.dev
   GITHUB_REPO=seu-usuario/SquadVault
   ```
2. Garanta que `app/google-services.json` está presente.
3. Compile e rode os testes:
   ```bash
   gradle :app:testDebugUnitTest
   gradle :app:assembleDebug
   ```
   O APK será gerado em `app/build/outputs/apk/debug/app-debug.apk`.

---

## SquadVault para Windows (Portable + Auto-Update)

O diretório `windows/` contém o port nativo para Windows construído em **Tauri v2 (Rust) + React/TypeScript + Firebase JS SDK**, com interface desktop widescreen (sidebar fixa com atalhos `Ctrl+1`–`Ctrl+7`, cards em grades responsivas, diálogos centralizados, Chat Rápido em painel lateral, 6 temas, botão *Fixar no topo*, ícone na bandeja do sistema e notificações nativas do Windows) e conectando-se à **mesma database Firestore** e **mesma conta Google** do app Android.

### Recursos Específicos do Windows
- **Executável Portable único (`.exe` ~10–15 MB):** Usa o WebView2 nativo do Windows 10/11 — não exige instalador.
- **Auto-atualização via GitHub Releases:** Verifica automaticamente releases novas em `MiguelNS101/SquadVault`, baixa o `.exe` portátil com barra de progresso, valida o executável, substitui o binário automaticamente e reinicia o app.
- **Login Google sem bloqueio de WebView:** Abre o navegador padrão do Windows em loopback seguro (`http://localhost:<porta>`) e sincroniza o mesmo `uid` do Android.
- **System Tray + Fixar no Topo:** Minimiza para a bandeja continuando a receber alertas nativos de Chat, 2FA, Cutucões, Fila e Radar Steam (6h).

### Build Local (Windows)
1. Copie `windows/.env.example` para `windows/.env` e informe sua `VITE_FIREBASE_API_KEY` (ou cole seu `firebaseConfig` / `google-services.json` na primeira abertura do app).
2. Instale e compile:
   ```powershell
   cd windows
   npm install
   npm test
   npm run tauri:build
   ```
   O executável portable único será gerado em `windows/src-tauri/target/release/squadvault-windows.exe`.

### Release Automática no GitHub Actions
O workflow `.github/workflows/windows-build-release.yml` roda os testes, gera `SquadVault-Windows-Portable-vX.Y.Z.exe` e anexa o executável diretamente na mesma **GitHub Release** das tags `v*` (junto do APK Android), reaproveitando inclusive o secret `GOOGLE_SERVICES_JSON_BASE64` já configurado se `VITE_FIREBASE_API_KEY` não estiver definido separadamente.

