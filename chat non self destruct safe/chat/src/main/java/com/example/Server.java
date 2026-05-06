package com.example;
// Server.java
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Server {

    private static final int MAIN_PORT = 5000;
    private static final int BACKUP_PORT = 5001;
    private static final int HISTORY_LIMIT = 300;
    private static final Path HISTORY_FILE = Paths.get(
            System.getProperty("user.home"),
            "SecureChat",
            "history.log");
    private static final Path CONTACTS_FILE = Paths.get(
            System.getProperty("user.home"),
            "SecureChat",
            "contacts.log");

    private static final Map<String, ClientHandler> users = new ConcurrentHashMap<>();
    private static final List<String> history = Collections.synchronizedList(new ArrayList<>());
    private static final Map<String, StoredMessage> messageIndex = new ConcurrentHashMap<>();
    private static final Map<String, String> contactIps = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        loadHistory();
        loadContacts();
        new Thread(() -> startServer(MAIN_PORT), "secure-chat-main").start();
        new Thread(() -> startServer(BACKUP_PORT), "secure-chat-backup").start();
    }

    private static void startServer(int port) {
        try (ServerSocket server = new ServerSocket(port)) {
            System.out.println("Server started on port " + port);

            while (true) {
                Socket socket = server.accept();
                new ClientHandler(socket, port).start();
            }

        } catch (Exception e) {
            System.out.println("Server port " + port + " stopped: " + e.getMessage());
        }
    }

    private static String time() {
        return new SimpleDateFormat("HH:mm").format(new Date());
    }

    private static void addHistory(String packet) {
        if (!packet.startsWith(ChatProtocol.CHAT + "|")) {
            return;
        }

        synchronized (history) {
            history.add(packet);
            indexStoredMessage(packet);

            while (history.size() > HISTORY_LIMIT) {
                String removed = history.remove(0);
                String removedId = packetId(removed);

                if (removedId != null) {
                    messageIndex.remove(removedId);
                }
            }

            saveHistory();
        }
    }

    private static void loadHistory() {
        synchronized (history) {
            if (!history.isEmpty() || !Files.exists(HISTORY_FILE)) {
                return;
            }

            try {
                List<String> lines = Files.readAllLines(HISTORY_FILE, StandardCharsets.UTF_8);

                for (String line : lines) {
                    String packet = normalizeHistoryPacket(decryptStoredLine(line));

                    if (packet.startsWith(ChatProtocol.CHAT + "|")) {
                        history.add(packet);
                        indexStoredMessage(packet);
                    }
                }

                while (history.size() > HISTORY_LIMIT) {
                    history.remove(0);
                }

                saveHistory();

            } catch (IOException e) {
                System.out.println("History was not loaded: " + e.getMessage());
            }
        }
    }

    private static void saveHistory() {
        try {
            Files.createDirectories(HISTORY_FILE.getParent());
            List<String> encrypted = new ArrayList<>();

            for (String packet : history) {
                encrypted.add(EncryptionUtil.encrypt(packet));
            }

            Files.write(HISTORY_FILE, encrypted, StandardCharsets.UTF_8);

        } catch (Exception e) {
            System.out.println("History was not saved: " + e.getMessage());
        }
    }

    private static void clearHistory(String actor) {
        synchronized (history) {
            for (String packet : history) {
                String id = packetId(packet);

                if (id != null) {
                    messageIndex.remove(id);
                }
            }

            history.clear();
            saveHistory();
        }

        broadcast(ChatProtocol.CLEAR + "|" + ChatProtocol.encode(
                "[" + time() + "] Public message history was cleared by " + actor));
    }

    private static void loadContacts() {
        if (!Files.exists(CONTACTS_FILE)) {
            return;
        }

        try {
            for (String line : Files.readAllLines(CONTACTS_FILE, StandardCharsets.UTF_8)) {
                String record = decryptStoredLine(line);
                String[] parts = record.split("\\|", 2);

                if (parts.length == 2 && !parts[0].isEmpty()) {
                    contactIps.put(parts[0], parts[1]);
                }
            }

        } catch (Exception e) {
            System.out.println("Contacts were not loaded: " + e.getMessage());
        }
    }

    private static void saveContacts() {
        try {
            Files.createDirectories(CONTACTS_FILE.getParent());
            List<String> encrypted = new ArrayList<>();
            List<String> names = new ArrayList<>(contactIps.keySet());
            Collections.sort(names);

            for (String name : names) {
                encrypted.add(EncryptionUtil.encrypt(name + "|" + contactIps.get(name)));
            }

            Files.write(CONTACTS_FILE, encrypted, StandardCharsets.UTF_8);

        } catch (Exception e) {
            System.out.println("Contacts were not saved: " + e.getMessage());
        }
    }

    private static String decryptStoredLine(String line) {
        try {
            return EncryptionUtil.decrypt(line);
        } catch (Exception e) {
            return line;
        }
    }

    private static String normalizeHistoryPacket(String packet) {
        String[] parts = packet.split("\\|", -1);

        if (parts.length == 4 && ChatProtocol.CHAT.equals(parts[0])) {
            return ChatProtocol.CHAT + "|" + UUID.randomUUID()
                    + "|" + parts[1]
                    + "|" + parts[2]
                    + "|" + parts[3];
        }

        return packet;
    }

    private static void indexStoredMessage(String packet) {
        String[] parts = packet.split("\\|", -1);

        if (parts.length >= 5 && ChatProtocol.CHAT.equals(parts[0])) {
            messageIndex.put(parts[1], StoredMessage.publicMessage(parts[1],
                    ChatProtocol.decode(parts[3])));
        }
    }

    private static String packetId(String packet) {
        String[] parts = packet.split("\\|", -1);

        if (parts.length >= 2
                && (ChatProtocol.CHAT.equals(parts[0]) || ChatProtocol.PRIVATE.equals(parts[0]))) {
            return parts[1];
        }

        return null;
    }

    private static void broadcast(String packet) {
        for (ClientHandler client : users.values()) {
            client.send(packet);
        }
    }

    private static void broadcastExcept(String packet, ClientHandler ignoredClient) {
        for (ClientHandler client : users.values()) {
            if (client != ignoredClient) {
                client.send(packet);
            }
        }
    }

    private static void updateUsers() {
        List<String> names = new ArrayList<>(users.keySet());
        Collections.sort(names);
        List<ChatProtocol.UserInfo> infos = new ArrayList<>();

        for (String name : names) {
            infos.add(new ChatProtocol.UserInfo(name, contactIps.get(name)));
        }

        broadcast(ChatProtocol.usersPacketWithIps(infos));
    }

    private static void deleteMessage(String id, ClientHandler requester) {
        if (id == null || id.trim().isEmpty()) {
            requester.send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode("Message id is empty"));
            return;
        }

        StoredMessage stored = messageIndex.get(id);

        if (stored == null) {
            requester.send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                    "This message cannot be deleted anymore"));
            return;
        }

        if (!stored.canDelete(requester.name)) {
            requester.send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                    "You can delete only your own conversation messages"));
            return;
        }

        if (stored.publicMessage) {
            boolean removed = false;

            synchronized (history) {
                for (int i = history.size() - 1; i >= 0; i--) {
                    if (id.equals(packetId(history.get(i)))) {
                        history.remove(i);
                        removed = true;
                        break;
                    }
                }

                if (removed) {
                    saveHistory();
                }
            }

            if (removed) {
                messageIndex.remove(id);
                broadcast(ChatProtocol.DELETE + "|" + id + "|" + ChatProtocol.encode(
                        "Message deleted by " + requester.name));
            } else {
                requester.send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Message was not found in public history"));
            }

            return;
        }

        messageIndex.remove(id);
        String packet = ChatProtocol.DELETE + "|" + id + "|" + ChatProtocol.encode(
                "Private message deleted by " + requester.name);
        ClientHandler sender = users.get(stored.sender);
        ClientHandler receiver = users.get(stored.receiver);

        if (sender != null) {
            sender.send(packet);
        }

        if (receiver != null && receiver != sender) {
            receiver.send(packet);
        }
    }

    static class StoredMessage {
        final String id;
        final String sender;
        final String receiver;
        final boolean publicMessage;

        StoredMessage(String id, String sender, String receiver, boolean publicMessage) {
            this.id = id;
            this.sender = sender;
            this.receiver = receiver;
            this.publicMessage = publicMessage;
        }

        static StoredMessage publicMessage(String id, String sender) {
            return new StoredMessage(id, sender, "", true);
        }

        static StoredMessage privateMessage(String id, String sender, String receiver) {
            return new StoredMessage(id, sender, receiver, false);
        }

        boolean canDelete(String requester) {
            return requester.equals(sender) || requester.equals(receiver);
        }
    }

    static class ClientHandler extends Thread {

        private final Socket socket;
        private final int port;
        private BufferedReader in;
        private PrintWriter out;
        private String name = "";
        private String remoteIp = "";
        private final Set<String> blockedFileIds = ConcurrentHashMap.newKeySet();

        ClientHandler(Socket socket, int port) {
            this.socket = socket;
            this.port = port;
            if (socket.getInetAddress() != null) {
                this.remoteIp = socket.getInetAddress().getHostAddress();
            }
        }

        public void run() {
            try {
                in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                out = new PrintWriter(socket.getOutputStream(), true);

                if (!registerUser()) {
                    return;
                }

                send(ChatProtocol.WELCOME + "|" + ChatProtocol.encode(name)
                        + "|" + port);
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Connected to server port " + port));

                synchronized (history) {
                    for (String packet : history) {
                        send(packet);
                    }
                }

                String joined = ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "[" + time() + "] " + name + " joined");
                addHistory(joined);
                broadcast(joined);
                updateUsers();

                String encrypted;

                while ((encrypted = in.readLine()) != null) {
                    process(EncryptionUtil.decrypt(encrypted));
                }

            } catch (Exception e) {
                // Disconnects are expected in a chat system; cleanup is done in finally.
            } finally {
                disconnect();
            }
        }

        private boolean registerUser() throws Exception {
            String encrypted = in.readLine();

            if (encrypted == null) {
                return false;
            }

            String packet = EncryptionUtil.decrypt(encrypted);
            String[] parts = packet.split("\\|", 2);

            if (parts.length != 2 || !ChatProtocol.HELLO.equals(parts[0])) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Connection rejected: invalid protocol"));
                return false;
            }

            String requestedName = ChatProtocol.decode(parts[1]).trim();

            if (!isValidName(requestedName)) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Name must contain 1-24 letters, digits, '_' or '-'"));
                return false;
            }

            ClientHandler previous = users.putIfAbsent(requestedName, this);

            if (previous != null) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Name is already busy"));
                return false;
            }

            name = requestedName;
            contactIps.put(name, remoteIp);
            saveContacts();
            return true;
        }

        private boolean isValidName(String value) {
            return value.matches("[\\p{L}0-9_-]{1,24}");
        }

        private void process(String packet) {
            String[] parts = packet.split("\\|", -1);

            if (parts.length == 0) {
                return;
            }

            switch (parts[0]) {
                case ChatProtocol.TEXT:
                    if (parts.length >= 2) {
                        processText(ChatProtocol.decode(parts[1]).trim());
                    }
                    break;

                case ChatProtocol.FILE_BEGIN:
                    if (parts.length >= 4) {
                        forwardFileBegin(parts);
                    }
                    break;

                case ChatProtocol.FILE_CHUNK:
                    if (parts.length >= 3 && !blockedFileIds.contains(parts[1])) {
                        broadcastExcept(packet, this);
                    }
                    break;

                case ChatProtocol.FILE_END:
                    if (parts.length >= 2) {
                        if (blockedFileIds.remove(parts[1])) {
                            return;
                        }

                        broadcastExcept(packet, this);
                    }
                    break;

                case ChatProtocol.DELETE:
                    if (parts.length >= 2) {
                        deleteMessage(parts[1], this);
                    }
                    break;

                default:
                    send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                            "Unknown packet: " + parts[0]));
                    break;
            }
        }

        private void processText(String text) {
            if (text.isEmpty()) {
                return;
            }

            if ("/help".equalsIgnoreCase(text)) {
                sendHelp();
                return;
            }

            if ("/clearhistory".equalsIgnoreCase(text)) {
                clearHistory(name);
                return;
            }

            if ("/clear".equalsIgnoreCase(text)) {
                send(ChatProtocol.CLEAR + "|" + ChatProtocol.encode("Local messages cleared"));
                return;
            }

            if (text.startsWith("/name ")) {
                renameUser(text.substring(6).trim());
                return;
            }

            if (text.startsWith("/msg ")) {
                sendPrivate(text);
                return;
            }

            if (text.startsWith("/multi ")) {
                sendMulti(text);
                return;
            }

            String id = UUID.randomUUID().toString();
            String packet = ChatProtocol.CHAT + "|" + id
                    + "|" + time()
                    + "|" + ChatProtocol.encode(name)
                    + "|" + ChatProtocol.encode(text);

            addHistory(packet);
            broadcast(packet);
        }

        private void sendPrivate(String text) {
            String[] parts = text.split(" ", 3);

            if (parts.length < 3) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Usage: /msg user message"));
                return;
            }

            ClientHandler receiver = users.get(parts[1]);

            if (receiver == null) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "User not found: " + parts[1]));
                return;
            }

            String id = UUID.randomUUID().toString();
            String receiverPacket = ChatProtocol.PRIVATE + "|" + id
                    + "|" + time()
                    + "|" + ChatProtocol.encode(name)
                    + "|" + ChatProtocol.encode(name)
                    + "|" + ChatProtocol.encode(parts[2]);
            String senderPacket = ChatProtocol.PRIVATE + "|" + id
                    + "|" + time()
                    + "|" + ChatProtocol.encode(parts[1])
                    + "|" + ChatProtocol.encode(name)
                    + "|" + ChatProtocol.encode(parts[2]);

            messageIndex.put(id, StoredMessage.privateMessage(id, name, parts[1]));
            receiver.send(receiverPacket);

            if (receiver != this) {
                send(senderPacket);
            }
        }

        private void sendMulti(String text) {
            String[] parts = text.split(" ", 3);

            if (parts.length < 3) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Usage: /multi user1,user2 message"));
                return;
            }

            Set<String> names = new LinkedHashSet<>();
            Collections.addAll(names, parts[1].split(","));

            boolean delivered = false;

            for (String targetName : names) {
                String target = targetName.trim();
                ClientHandler receiver = users.get(target);

                if (receiver != null) {
                    String id = UUID.randomUUID().toString();
                    String now = time();
                    String receiverPacket = ChatProtocol.PRIVATE + "|" + id
                            + "|" + now
                            + "|" + ChatProtocol.encode(name)
                            + "|" + ChatProtocol.encode(name)
                            + "|" + ChatProtocol.encode(parts[2]);
                    String senderPacket = ChatProtocol.PRIVATE + "|" + id
                            + "|" + now
                            + "|" + ChatProtocol.encode(target)
                            + "|" + ChatProtocol.encode(name)
                            + "|" + ChatProtocol.encode(parts[2]);

                    messageIndex.put(id, StoredMessage.privateMessage(id, name, target));
                    receiver.send(receiverPacket);
                    send(senderPacket);
                    delivered = true;
                }
            }

            if (!delivered) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "No recipients found for /multi"));
            }
        }

        private void renameUser(String newName) {
            if (!isValidName(newName)) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Name must contain 1-24 letters, digits, '_' or '-'"));
                return;
            }

            if (newName.equals(name)) {
                send(ChatProtocol.NAME + "|" + ChatProtocol.encode(name));
                return;
            }

            ClientHandler previous = users.putIfAbsent(newName, this);

            if (previous != null) {
                send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                        "Name is already busy"));
                return;
            }

            String oldName = name;
            users.remove(oldName, this);
            name = newName;
            contactIps.remove(oldName);
            contactIps.put(name, remoteIp);
            saveContacts();

            send(ChatProtocol.NAME + "|" + ChatProtocol.encode(name));
            broadcast(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                    "[" + time() + "] " + oldName + " changed name to " + name));
            updateUsers();
        }

        private void sendHelp() {
            send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                    "Commands:\n"
                            + "/help - show help\n"
                            + "/name newName - change your name linked to this IP\n"
                            + "/clear - clear this chat window\n"
                            + "/clearhistory - delete saved public history for everyone\n"
                            + "/msg user message - private message\n"
                            + "/multi user1,user2 message - message to several users\n"
                            + "Clear -> Delete last message removes it from both online sides\n"
                            + "You can also select an online user in the right panel and send normally\n"
                            + "File button - send a file up to 10 MB\n"
                            + "Received files can be saved to Downloads/SecureChat or another path"));
        }

        private void forwardFileBegin(String[] parts) {
            String id = parts[1];
            String fileName = ChatProtocol.decode(parts[2]);
            long size;

            try {
                size = Long.parseLong(parts[3]);
            } catch (Exception e) {
                blockedFileIds.add(id);
                send(ChatProtocol.FILE_ERROR + "|" + id + "|"
                        + ChatProtocol.encode("Invalid file size"));
                return;
            }

            if (size <= 0 || size > ChatProtocol.MAX_FILE_SIZE) {
                blockedFileIds.add(id);
                send(ChatProtocol.FILE_ERROR + "|" + id + "|"
                        + ChatProtocol.encode("File is too large. Maximum size is 10 MB."));
                return;
            }

            String packet = ChatProtocol.FILE_BEGIN + "|" + id
                    + "|" + time()
                    + "|" + ChatProtocol.encode(name)
                    + "|" + ChatProtocol.encode(fileName)
                    + "|" + size;

            broadcastExcept(packet, this);
            send(ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                    "Streaming file to online users: " + fileName));
        }

        private void send(String packet) {
            try {
                out.println(EncryptionUtil.encrypt(packet));
            } catch (Exception e) {
                // The next read/write cycle will close this client.
            }
        }

        private void disconnect() {
            try {
                if (!name.isEmpty()) {
                    users.remove(name, this);

                    String left = ChatProtocol.SYSTEM + "|" + ChatProtocol.encode(
                            "[" + time() + "] " + name + " left");
                    addHistory(left);
                    broadcast(left);
                    updateUsers();
                }

                socket.close();

            } catch (Exception e) {
                // Nothing else to clean up.
            }
        }
    }
}
