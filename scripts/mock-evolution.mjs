import http from "node:http";

const port = Number(process.env.MOCK_EVOLUTION_PORT || 4010);
const expectedKey = process.env.MOCK_EVOLUTION_KEY || "mock-key";
const messages = [];
const instances = new Map();

function json(res, status, body) {
  res.writeHead(status, { "Content-Type": "application/json" });
  res.end(JSON.stringify(body));
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let raw = "";
    req.on("data", (chunk) => {
      raw += chunk;
    });
    req.on("end", () => resolve(raw));
    req.on("error", reject);
  });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || "/", `http://127.0.0.1:${port}`);

  if (req.method === "GET" && url.pathname === "/_messages") {
    json(res, 200, messages);
    return;
  }

  const key = req.headers.apikey;
  if (key !== expectedKey) {
    json(res, 401, { error: "apikey inválida" });
    return;
  }

  const send = url.pathname.match(/^\/message\/sendText\/([^/]+)$/);
  if (req.method === "POST" && send) {
    let body = {};
    try {
      body = JSON.parse((await readBody(req)) || "{}");
    } catch {
      json(res, 400, { error: "JSON inválido" });
      return;
    }
    const entry = {
      instance: decodeURIComponent(send[1]),
      number: body.number,
      text: body.text,
      at: new Date().toISOString(),
    };
    messages.push(entry);
    json(res, 201, {
      key: { remoteJid: `${body.number}@s.whatsapp.net`, fromMe: true, id: `MOCK${messages.length}` },
      status: "PENDING",
    });
    return;
  }

  if (req.method === "POST" && url.pathname === "/instance/create") {
    let body = {};
    try {
      body = JSON.parse((await readBody(req)) || "{}");
    } catch {
      json(res, 400, { error: "JSON inválido" });
      return;
    }
    const name = String(body.instanceName || "");
    instances.set(name, { state: "close", number: body.number || null });
    json(res, 201, {
      instance: { instanceName: name, state: "close" },
      qrcode: body.number ? { pairingCode: "MOCKCODE" } : undefined,
    });
    return;
  }

  const stateMatch = url.pathname.match(/^\/instance\/connectionState\/([^/]+)$/);
  if (req.method === "GET" && stateMatch) {
    const name = decodeURIComponent(stateMatch[1]);
    const current = instances.get(name);
    if (!current) {
      json(res, 404, { error: "instance does not exist" });
      return;
    }
    json(res, 200, { instance: { instanceName: name, state: current.state } });
    return;
  }

  const connectMatch = url.pathname.match(/^\/instance\/connect\/([^/]+)$/);
  if (req.method === "GET" && connectMatch) {
    const name = decodeURIComponent(connectMatch[1]);
    if (!instances.has(name)) {
      json(res, 404, { error: "instance does not exist" });
      return;
    }
    const number = url.searchParams.get("number");
    json(res, 200, {
      pairingCode: number ? "ABCD1234" : null,
      base64:
        "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
      count: 1,
    });
    return;
  }

  const logoutMatch = url.pathname.match(/^\/instance\/logout\/([^/]+)$/);
  if (req.method === "DELETE" && logoutMatch) {
    const name = decodeURIComponent(logoutMatch[1]);
    const current = instances.get(name);
    if (current) current.state = "close";
    json(res, 200, { status: "SUCCESS" });
    return;
  }

  const deleteMatch = url.pathname.match(/^\/instance\/delete\/([^/]+)$/);
  if (req.method === "DELETE" && deleteMatch) {
    instances.delete(decodeURIComponent(deleteMatch[1]));
    json(res, 200, { status: "SUCCESS" });
    return;
  }

  if (req.method === "GET" && url.pathname === "/instance/fetchInstances") {
    const wanted = url.searchParams.get("instanceName");
    const rows = [];
    for (const [name, current] of instances.entries()) {
      if (!wanted || wanted === name) {
        rows.push({ name, ownerJid: current.ownerJid || null, connectionStatus: current.state });
      }
    }
    json(res, 200, rows);
    return;
  }

  json(res, 404, { error: "não encontrado" });
});

server.listen(port, "127.0.0.1", () => {
  console.log(`Mock da Evolution API em http://127.0.0.1:${port}`);
});
