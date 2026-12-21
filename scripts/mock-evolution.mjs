import http from "node:http";

const port = Number(process.env.MOCK_EVOLUTION_PORT || 4010);
const expectedKey = process.env.MOCK_EVOLUTION_KEY || "mock-key";
const messages = [];

const server = http.createServer((req, res) => {
  const url = new URL(req.url || "/", `http://127.0.0.1:${port}`);

  if (req.method === "GET" && url.pathname === "/_messages") {
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify(messages));
    return;
  }

  const match = url.pathname.match(/^\/message\/sendText\/([^/]+)$/);
  if (req.method === "POST" && match) {
    const key = req.headers.apikey;
    if (key !== expectedKey) {
      res.writeHead(401, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ error: "apikey inválida" }));
      return;
    }
    let raw = "";
    req.on("data", (chunk) => {
      raw += chunk;
    });
    req.on("end", () => {
      let body = {};
      try {
        body = JSON.parse(raw || "{}");
      } catch {
        res.writeHead(400, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: "JSON inválido" }));
        return;
      }
      const entry = {
        instance: decodeURIComponent(match[1]),
        number: body.number,
        text: body.text,
        at: new Date().toISOString(),
      };
      messages.push(entry);
      res.writeHead(201, { "Content-Type": "application/json" });
      res.end(
        JSON.stringify({
          key: { remoteJid: `${body.number}@s.whatsapp.net`, fromMe: true, id: `MOCK${messages.length}` },
          status: "PENDING",
        }),
      );
    });
    return;
  }

  res.writeHead(404, { "Content-Type": "application/json" });
  res.end(JSON.stringify({ error: "não encontrado" }));
});

server.listen(port, "127.0.0.1", () => {
  console.log(`Mock da Evolution API em http://127.0.0.1:${port}`);
});
