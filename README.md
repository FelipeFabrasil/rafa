# Rafa Pilates

Sistema do estúdio para agenda, prontuário, mensalidades e mensagens automáticas de WhatsApp pela Evolution API.

A interface está em português do Brasil.

## O que o sistema faz

- **Agenda:** cria, remarca e cancela horários, com visão por dia e por semana.
- **Prontuário:** anamnese e evolução clínica de cada paciente ao longo do tempo.
- **Financeiro:** mensalidades com vencimento, valores em aberto, pagos e atrasados.
- **Mensagens:** ao agendar ou remarcar um horário, e quando uma mensalidade está perto de vencer ou já venceu, o sistema tenta enviar WhatsApp pela Evolution API.

Se a Evolution API não estiver configurada, agenda, prontuário e financeiro continuam funcionando. A falha do envio aparece na tela e no histórico de mensagens.

## Como rodar

```bash
npm install
cp .env.example .env.local
npm run db:seed
npm run dev
```

Abra [http://localhost:3000](http://localhost:3000).

Acesso de demonstração:

- usuário: `equipe`
- senha: `rafa123`

Os dados de demonstração também são criados sozinhos na primeira abertura, se o banco estiver vazio.

## Evolution API

Preencha em `.env.local`:

```bash
EVOLUTION_BASE_URL=https://sua-evolution
EVOLUTION_API_KEY=sua-chave
EVOLUTION_INSTANCE=nome-da-instancia
EVOLUTION_REMINDER_DAYS=3
```

Nenhuma chave fica no código. O envio usa `POST {EVOLUTION_BASE_URL}/message/sendText/{EVOLUTION_INSTANCE}` com o cabeçalho `apikey`.

Os lembretes de mensalidade rodam ao iniciar o servidor, a cada 15 minutos, e também pelo botão em **Mensagens**. Para processar manualmente:

```bash
npm run jobs:lembretes
```

### Mock local, sem credenciais reais

```bash
MOCK_EVOLUTION_KEY=mock-key npm run mock:evolution
```

No `.env.local`:

```bash
EVOLUTION_BASE_URL=http://127.0.0.1:4010
EVOLUTION_API_KEY=mock-key
EVOLUTION_INSTANCE=rafa
```

## Verificação dos fluxos

```bash
npm run test:flows
```

Esse script cobre agendamento, remarcação, cancelamento, evolução no prontuário, situação das mensalidades, falha segura sem credenciais e envio com um mock da Evolution API.

## Dados locais

O banco SQLite fica em `data/rafa.db` e não entra no Git. Para recriar a demonstração:

```bash
npm run db:seed
```
