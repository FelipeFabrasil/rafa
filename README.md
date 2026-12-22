# Studio Movimente

Sistema do estúdio com backend em Java Spring Boot e frontend em React. A interface está em português do Brasil.

Cobre agenda, prontuário, mensalidades e mensagens automáticas de WhatsApp pela Evolution API.

## O que o sistema faz

- **Agenda:** cria, remarca e cancela horários, com visão por dia e por semana.
- **Prontuário:** anamnese e evolução clínica de cada paciente ao longo do tempo.
- **Financeiro:** mensalidades com vencimento, valores em aberto, pagos e atrasados.
- **Mensagens:** ao agendar ou remarcar um horário, cerca de 24 horas antes da aula, e quando uma mensalidade está perto de vencer ou já venceu, o sistema tenta enviar WhatsApp pela Evolution API.

Se a Evolution API não estiver configurada, agenda, prontuário e financeiro continuam funcionando. A falha do envio aparece na tela e no histórico de mensagens.

## Como rodar

É preciso ter Java 21, Maven e Node.js.

### Backend

```bash
cd backend
cp ../.env.example .env
set -a && source .env && set +a
mvn spring-boot:run
```

A API sobe em [http://localhost:8080](http://localhost:8080). O banco H2 fica em `backend/data/rafa`. Os dados de demonstração são criados sozinhos na primeira abertura, se o banco estiver vazio.

### Frontend

Em outro terminal:

```bash
cd frontend
npm install
npm run dev
```

Abra [http://localhost:5173](http://localhost:5173). O Vite encaminha `/api` para o backend.

Acesso de demonstração:

- usuário: `equipe`
- senha: `rafa123`

## Evolution API

As credenciais entram só por ambiente:

```bash
EVOLUTION_BASE_URL=https://sua-evolution
EVOLUTION_API_KEY=sua-chave
EVOLUTION_INSTANCE=nome-da-instancia
```

Nenhuma chave fica no código. O envio usa `POST {EVOLUTION_BASE_URL}/message/sendText/{EVOLUTION_INSTANCE}` com o cabeçalho `apikey`.

Na tela **Mensagens**, a equipe conecta o WhatsApp da instância `EVOLUTION_INSTANCE`: status, QR, código por número e desconectar. A API autenticada fica em `/api/whatsapp/status`, `/api/whatsapp/qr`, `/api/whatsapp/pairing-code` e `/api/whatsapp/disconnect`. Essas rotas só operam a instância do ambiente e não devolvem a chave.

Os lembretes de mensalidade e o lembrete de horário (cerca de 24 horas antes da aula) rodam ao iniciar o servidor e a cada 15 minutos. O botão em **Mensagens** processa os lembretes de mensalidade.

### Mock local, sem credenciais reais

```bash
MOCK_EVOLUTION_KEY=mock-key node scripts/mock-evolution.mjs
```

No ambiente do backend:

```bash
EVOLUTION_BASE_URL=http://127.0.0.1:4010
EVOLUTION_API_KEY=mock-key
EVOLUTION_INSTANCE=rafa
```

## Verificação dos fluxos

```bash
cd backend
mvn test
```

Os testes cobrem login, agenda, remarcação, cancelamento, evolução no prontuário, situação das mensalidades, o lembrete de 24 horas e falha segura sem credenciais da Evolution API.
