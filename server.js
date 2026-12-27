const express = require("express");
const http = require("http");
const { Server } = require("socket.io");
const crypto = require("crypto");
const path = require("path");

const app = express();
const server = http.createServer(app);
const io = new Server(server, {
  cors: { origin: true, methods: ["GET", "POST"] },
  pingInterval: 25000,
  pingTimeout: 20000
});

const PORT = process.env.PORT || 3000;
const rooms = new Map();
const players = new Map(); // playerId -> { socketId, name }
const socketPlayers = new Map(); // socketId -> playerId

app.use(express.static(path.join(__dirname, "public")));
app.get("/", (_req, res) => res.sendFile(path.join(__dirname, "index.html")));
app.get("/health", (_req, res) => res.json({ ok: true, service: "YASO LASER server" }));

function makeCode() {
  let code;
  do { code = String(100000 + crypto.randomInt(0, 900000)); }
  while (rooms.has(code));
  return code;
}
function safeName(value) {
  const name = String(value || "YASO PLAYER").trim().slice(0, 18);
  return name || "YASO PLAYER";
}
function publicRoom(room) {
  return {
    code: room.code,
    hostPlayerId: room.hostPlayerId,
    status: room.status,
    players: [...room.players.values()].map(p => ({
      playerId: p.playerId, name: p.name, host: p.playerId === room.hostPlayerId
    }))
  };
}
function sendRoom(room) {
  io.to(room.code).emit("room:update", publicRoom(room));
}
function removeFromRoom(socket) {
  const playerId = socketPlayers.get(socket.id);
  if (!playerId) return;
  for (const [code, room] of rooms) {
    if (!room.players.has(playerId)) continue;
    room.players.delete(playerId);
    socket.leave(code);
    if (room.players.size === 0) {
      rooms.delete(code);
    } else {
      if (room.hostPlayerId === playerId) {
        room.hostPlayerId = room.players.keys().next().value;
      }
      sendRoom(room);
    }
    break;
  }
}
function fail(socket, message) { socket.emit("room:error", message); }

io.on("connection", socket => {
  socket.on("player:register", data => {
    const playerId = String(data?.playerId || "").replace(/\D/g, "").slice(0, 6);
    if (!/^\d{6}$/.test(playerId)) return;
    const old = players.get(playerId);
    if (old && old.socketId !== socket.id) {
      const oldSocket = io.sockets.sockets.get(old.socketId);
      if (oldSocket) oldSocket.disconnect(true);
    }
    const name = safeName(data?.name);
    players.set(playerId, { socketId: socket.id, name });
    socketPlayers.set(socket.id, playerId);
    socket.data.playerId = playerId;
    socket.data.name = name;
  });

  socket.on("player:update", data => {
    const playerId = socket.data.playerId;
    if (!playerId) return;
    socket.data.name = safeName(data?.name);
    players.set(playerId, { socketId: socket.id, name: socket.data.name });
    for (const room of rooms.values()) {
      const p = room.players.get(playerId);
      if (p) { p.name = socket.data.name; sendRoom(room); }
    }
  });

  socket.on("room:create", data => {
    const playerId = socket.data.playerId;
    if (!playerId) return fail(socket, "أعد تحميل اللعبة وحاول مرة أخرى");
    removeFromRoom(socket);
    const code = makeCode();
    const room = {
      code, hostPlayerId: playerId, status: "waiting",
      players: new Map([[playerId, { playerId, name: safeName(data?.name || socket.data.name) }]])
    };
    rooms.set(code, room);
    socket.join(code);
    socket.emit("room:created", publicRoom(room));
  });

  socket.on("room:join", data => {
    const playerId = socket.data.playerId;
    const code = String(data?.code || "");
    const room = rooms.get(code);
    if (!playerId) return fail(socket, "أعد تحميل اللعبة وحاول مرة أخرى");
    if (!room) return fail(socket, "الغرفة غير موجودة");
    if (room.status !== "waiting") return fail(socket, "المباراة بدأت بالفعل");
    if (!room.players.has(playerId) && room.players.size >= 8) return fail(socket, "الغرفة ممتلئة: الحد الأقصى 8 لاعبين");
    removeFromRoom(socket);
    room.players.set(playerId, { playerId, name: safeName(data?.name || socket.data.name) });
    socket.join(code);
    socket.emit("room:joined", publicRoom(room));
    sendRoom(room);
  });

  socket.on("room:start", () => {
    const playerId = socket.data.playerId;
    for (const room of rooms.values()) {
      if (!room.players.has(playerId)) continue;
      if (room.hostPlayerId !== playerId) return fail(socket, "صاحب الغرفة فقط يمكنه بدء المباراة");
      if (room.players.size < 2) return fail(socket, "لازم يكون في الغرفة لاعبان على الأقل");
      if (room.status !== "waiting") return fail(socket, "المباراة بدأت بالفعل");
      room.status = "playing";
      io.to(room.code).emit("game:start", publicRoom(room));
      sendRoom(room);
      return;
    }
    fail(socket, "أنشئ غرفة أو انضم إلى غرفة أولاً");
  });

  socket.on("room:leave", () => removeFromRoom(socket));

  socket.on("friend:request", data => {
    const fromPlayerId = socket.data.playerId;
    const toPlayerId = String(data?.toPlayerId || "");
    const target = players.get(toPlayerId);
    if (!target) return fail(socket, "اللاعب غير متصل حالياً");
    io.to(target.socketId).emit("friend:request", { fromPlayerId });
  });

  socket.on("friend:message", data => {
    const fromPlayerId = socket.data.playerId;
    const toPlayerId = String(data?.toPlayerId || "");
    const text = String(data?.text || "").trim().slice(0, 160);
    const target = players.get(toPlayerId);
    if (!text) return;
    if (!target) return fail(socket, "الصديق غير متصل حالياً");
    io.to(target.socketId).emit("friend:message", { fromPlayerId, fromName: socket.data.name, text });
    socket.emit("friend:sent");
  });

  socket.on("disconnect", () => {
    removeFromRoom(socket);
    const playerId = socketPlayers.get(socket.id);
    if (playerId && players.get(playerId)?.socketId === socket.id) players.delete(playerId);
    socketPlayers.delete(socket.id);
  });
});

server.listen(PORT, "0.0.0.0", () => {
  console.log(`YASO LASER server listening on port ${PORT}`);
});
