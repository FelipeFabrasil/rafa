# Studio Movimente

Sistema do estúdio com backend em Java Spring Boot e frontend em React. A interface está em português do Brasil.

Cobre agenda, prontuário, mensalidades e mensagens automáticas de WhatsApp pela Evolution API.

## O que o sistema faz

- **Agenda:** uma agenda da Rafa para fisioterapia e Pilates. Cria, remarca e cancela horários, com visão por dia, semana e mês.
- **Cadastro:** tela só para registrar a pessoa. O cadastro novo exige escolher paciente (fisioterapia) ou aluno (pilates) e informar o WhatsApp com DDD. Na edição, o DDD só é conferido quando o telefone muda.
- **Pacientes e alunos:** lista de quem já está cadastrado. Cada pessoa aparece como paciente ou aluno. Cadastros antigos sem tipo ficam fora da lista até a equipe escolher o tipo. O sistema não inventa o tipo.
- **Prontuário:** anamnese e evolução clínica do paciente. No prontuário do paciente dá para baixar o PDF com o nome e as evoluções já salvas. O aluno usa a ficha de evolução diária de Pilates, com histórico sem limite de sessões. Na ficha do aluno dá para baixar o PDF da ficha, com até três sessões por página. No histórico do paciente e do aluno dá para buscar uma data, ver o registro daquele dia e baixar o PDF só dessa data. Se não houver registro, a tela avisa. O PDF do histórico completo continua disponível.
- **Financeiro:** mensalidades com vencimento, valores em aberto, pagos e atrasados. Para gerar um mês, a equipe confere uma lista com o valor e o dia de cada pessoa, tirados da última mensalidade dela. O valor alterado na lista passa a valer para os meses seguintes.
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

A API sobe em [http://localhost:8080](http://localhost:8080). O banco H2 fica em `backend/data/rafa`. Um banco novo começa vazio: o sistema não cadastra pacientes, alunos, horários, mensalidades, evoluções nem mensagens de exemplo.

Desenvolvimento e testes continuam no H2. Produção pode usar PostgreSQL com `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`.

### Frontend

Em outro terminal:

```bash
cd frontend
npm install
npm run dev
```

Abra [http://localhost:5173](http://localhost:5173). O Vite encaminha `/api` para o backend.

A interface carrega **Playfair Display** nos títulos e **Nunito Sans** no texto, nos formulários, nas tabelas e na agenda, pelo Google Fonts. O projeto não empacota os arquivos de fonte: depois do build, o navegador ainda busca essas famílias em `fonts.googleapis.com` e `fonts.gstatic.com`.

O login `equipe` continua valendo com a senha configurada em `STAFF_PASSWORD`. A responsável entra com o usuário `rafaela`. No primeiro acesso ela usa o código de `FIRST_ACCESS_CODE` e cria a própria senha. Se esquecer a senha, o mesmo código redefine o acesso. A senha fica gravada só como hash. Sem `FIRST_ACCESS_CODE` no servidor, o primeiro acesso e a recuperação dessa conta não funcionam. O login `equipe` continua valendo.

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

## Produção com PostgreSQL

O Postgres do Studio Movimente é próprio: container `movimente-db`, volume `movimente-db-data` e rede `movimente-db-net`. Ele escuta só em `127.0.0.1`. A porta sugerida é **5435**; confirme com `ss -tlnp` antes de subir. Não use 5433, 5434 nem o Postgres da Evolution (`movimente-evolution-db`).

```bash
cp deploy/movimente-db.env.example deploy/movimente-db.env
# preencha MOVIMENTE_DB_PASSWORD e confira MOVIMENTE_DB_PORT
docker compose --env-file deploy/movimente-db.env -f deploy/movimente-db.compose.yml up -d
```

No `.env` do backend:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5435/movimente
SPRING_DATASOURCE_USERNAME=movimente
SPRING_DATASOURCE_PASSWORD=a-mesma-senha-do-compose
```

### Cadastros de demonstração já gravados

Bancos que já rodaram a versão anterior podem ter os seis cadastros de exemplo. O script `scripts/limpar-dados-demonstracao.sql` só apaga a linha quando nome, telefone e e-mail batem juntos:

- Ana Beatriz Costa, `11900000001`, `ana.costa@exemplo.local`
- Bruno Henrique Lima, `11900000002`, `bruno.lima@exemplo.local`
- Camila Duarte, `11900000003`, `camila.duarte@exemplo.local`
- Diego Martins, `11900000004`, `diego.martins@exemplo.local`
- Elena Souza, `11900000005`, `elena.souza@exemplo.local`
- Fabio Nogueira, `11900000006`, `fabio.nogueira@exemplo.local`

A limpeza também remove agenda, mensalidades, evoluções e mensagens desses cadastros. Não apaga a tabela de pacientes inteira e não mexe nos logins. Confira o `SELECT` do script e faça backup antes de aplicar. Este repositório não executa essa limpeza no banco vivo.

### Cópia única do H2

A produção atual guarda os dados em `jdbc:h2:file:/var/lib/studio-movimente/rafa`. A cópia lê esse arquivo e grava pacientes, agenda, evolução, mensalidades e o histórico de mensagens no Postgres, preservando os IDs. O H2 não é apagado.

1. Pare `studio-movimente`, para o H2 não ficar bloqueado.
2. Faça backup de `/var/lib/studio-movimente/`.
3. Suba o `movimente-db`.
4. Gere o JAR e rode a cópia:

```bash
cd backend && mvn -DskipTests package
set -a && source .env && set +a
../scripts/migrate-h2-to-postgres.sh
```

O comando recusa bancos de outros sistemas e as portas 5433 e 5434. Se o Postgres de destino já tiver linhas, ele para. `--force` apaga só as tabelas do Movimente no destino e copia de novo.

5. Suba o backend já apontando para o Postgres.

Os testes `mvn test` seguem no H2 em memória. O teste da cópia só roda se houver um Postgres de teste acessível.

## Verificação dos fluxos

```bash
cd backend
mvn test
```

Os testes cobrem login, agenda, remarcação, cancelamento, regras de horário de paciente e aluno, evolução clínica, ficha de Pilates, o PDF da ficha, o PDF do prontuário, o PDF de uma data, situação das mensalidades, o lembrete de 24 horas e falha segura sem credenciais da Evolution API.

Na agenda, um horário de fisioterapia não se compartilha com ninguém. Vários alunos podem entrar na mesma aula de Pilates, no mesmo início. Fisioterapia e Pilates não se cruzam, e a mesma pessoa ou a Rafa não ficam em dois horários sobrepostos.
