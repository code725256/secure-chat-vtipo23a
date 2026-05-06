package com.example;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

public class ClientGUI {

    private static final int MAX_LOG_CHARS = 50000;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

    private final String myId;
    private final int port;
    private final PeerNode node;
    private final JFrame frame;
    private final JTextArea chatArea;
    private final JTextArea logArea;
    private final JTextField textField;
    private final JLabel statusLabel;
    private final JLabel selectedChatLabel;
    private final JCheckBox showRouteBox;
    private final DefaultListModel<String> chatModel;
    private final JList<String> chatList;
    private final Map<String, String> chatLabelToId;
    private final Map<String, List<ChatLine>> chats;
    private final Map<String, String> messageIdToChatId;
    private final Set<String> unreadChats;
    private volatile String selectedChatId;
    private boolean updatingChatsList = false;

    public ClientGUI(PeerNode node) {
        this.node = node;
        this.myId = node.getMyId();
        this.port = node.getPort();
        this.frame = new JFrame(ChatProtocol.APP_NAME + " Mesh - " + myId);
        this.chatArea = new JTextArea();
        this.logArea = new JTextArea();
        this.textField = new JTextField();
        this.statusLabel = new JLabel();
        this.selectedChatLabel = new JLabel("No chat selected");
        this.showRouteBox = new JCheckBox("Show route");
        this.chatModel = new DefaultListModel<>();
        this.chatList = new JList<>(chatModel);
        this.chatLabelToId = new HashMap<>();
        this.chats = new HashMap<>();
        this.messageIdToChatId = new HashMap<>();
        this.unreadChats = new HashSet<>();

        createWindow();
    }

    public void show() {
        frame.setVisible(true);
    }

    public void showMessage(String fromId, String text) {
        SwingUtilities.invokeLater(() -> {
            ChatLine line = new ChatLine(
                    "",
                    fromId,
                    myId,
                    text,
                    DeliveryTracker.STATUS_DELIVERED,
                    TIME_FORMAT.format(Instant.now()),
                    new ArrayList<>());
            addLineToChat(fromId, line, true);
        });
    }

    public void showSystemMessage(String text) {
        if (node.getConfig().showSystemLog) {
            appendLog("[system] " + text);
        }
    }

    public void refreshPeers() {
        SwingUtilities.invokeLater(this::refreshChatsList);
    }

    public void refreshConfigControls() {
        SwingUtilities.invokeLater(() -> {
            showRouteBox.setSelected(node.getConfig().showRoute);
            renderSelectedChat();
        });
    }

    public boolean isShowRoute() {
        return showRouteBox.isSelected();
    }

    public void updateDelivery(DeliveryTracker.DeliveryRecord record) {
        SwingUtilities.invokeLater(() -> updateDeliveryLine(record));
    }

    private void createWindow() {
        configureTextArea(chatArea, new Font("Segoe UI", Font.PLAIN, 14));
        configureTextArea(logArea, new Font("Consolas", Font.PLAIN, 12));
        showRouteBox.setSelected(node.getConfig().showRoute);

        textField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        textField.setToolTipText("Message text");

        chatList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        chatList.setFont(new Font("Consolas", Font.PLAIN, 12));
        chatList.addListSelectionListener(e -> {
            if (updatingChatsList) {
                return;
            }

            if (!e.getValueIsAdjusting()) {
                String label = chatList.getSelectedValue();
                selectedChatId = label == null ? null : chatLabelToId.get(label);

                if (selectedChatId != null) {
                    unreadChats.remove(selectedChatId);
                    ensureChat(selectedChatId);
                }

                selectedChatLabel.setText(selectedChatId == null ? "No chat selected" : "Chat with " + selectedChatId);
                renderSelectedChat();
            }
        });

        JButton sendButton = new JButton("Send");
        JButton settingsButton = new JButton("Settings");
        JButton discoverButton = new JButton("Discover peers");
        sendButton.setFont(new Font("Segoe UI", Font.BOLD, 13));
        sendButton.setFocusPainted(false);
        sendButton.setBackground(new Color(46, 92, 255));
        sendButton.setForeground(Color.WHITE);
        settingsButton.setFocusPainted(false);
        discoverButton.setFocusPainted(false);

        JLabel title = new JLabel(ChatProtocol.APP_NAME + " Mesh");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));

        statusLabel.setText("My ID: " + myId
                + " | Port: " + port
                + " | IP: " + NetworkInfoUtil.getPreferredIp()
                + " | VPN: " + NetworkInfoUtil.getVpnIpText());
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        statusLabel.setForeground(new Color(90, 98, 115));

        JPanel headerButtons = new JPanel();
        headerButtons.add(discoverButton);
        headerButtons.add(settingsButton);

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setBorder(BorderFactory.createEmptyBorder(14, 16, 10, 16));
        header.add(title, BorderLayout.NORTH);
        header.add(statusLabel, BorderLayout.SOUTH);
        header.add(headerButtons, BorderLayout.EAST);

        JPanel input = new JPanel(new BorderLayout(8, 0));
        input.setBorder(BorderFactory.createEmptyBorder(8, 16, 16, 16));
        input.add(new JLabel("Message"), BorderLayout.WEST);
        input.add(textField, BorderLayout.CENTER);
        input.add(sendButton, BorderLayout.EAST);

        JPanel bottom = new JPanel(new BorderLayout(8, 0));
        bottom.add(selectedChatLabel, BorderLayout.NORTH);
        bottom.add(input, BorderLayout.CENTER);
        bottom.add(showRouteBox, BorderLayout.SOUTH);

        JPanel chatsPanel = new JPanel(new BorderLayout(0, 6));
        chatsPanel.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 8));
        chatsPanel.setPreferredSize(new Dimension(260, 0));
        chatsPanel.add(new JLabel("Chats"), BorderLayout.NORTH);
        chatsPanel.add(new JScrollPane(chatList), BorderLayout.CENTER);

        JPanel chatPanel = new JPanel(new BorderLayout());
        chatPanel.add(new JLabel("Messages"), BorderLayout.NORTH);
        chatPanel.add(new JScrollPane(chatArea), BorderLayout.CENTER);

        JPanel logPanel = new JPanel(new BorderLayout());
        logPanel.add(new JLabel("Log"), BorderLayout.NORTH);
        logPanel.add(new JScrollPane(logArea), BorderLayout.CENTER);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chatPanel, logPanel);
        splitPane.setResizeWeight(0.75);
        splitPane.setDividerLocation(360);

        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(chatsPanel, BorderLayout.WEST);
        root.add(splitPane, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);

        frame.setContentPane(root);
        frame.setSize(980, 660);
        frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                frame.dispose();
                System.exit(0);
            }
        });

        Runnable send = this::sendCurrentText;
        sendButton.addActionListener(e -> send.run());
        textField.addActionListener(e -> send.run());
        settingsButton.addActionListener(e -> new SettingsGUI(frame, node, this).show());
        discoverButton.addActionListener(e -> discoverFromConfig());
        showRouteBox.addActionListener(e -> {
            node.getConfig().showRoute = showRouteBox.isSelected();
            renderSelectedChat();
        });

        refreshChatsList();
    }

    private void configureTextArea(JTextArea area, Font font) {
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(font);
        area.setMargin(new Insets(10, 10, 10, 10));
    }

    private void refreshChatsList() {
        if (updatingChatsList) {
            return;
        }

        updatingChatsList = true;

        try {
            String keepSelection = selectedChatId;
            String labelToRestore = null;
            chatModel.clear();
            chatLabelToId.clear();

            for (PeerStatus status : node.getPeerStatusTracker().getAll()) {
                ensureChat(status.peer.hostId);
                String label = formatChatLabel(status);
                chatModel.addElement(label);
                chatLabelToId.put(label, status.peer.hostId);

                if (status.peer.hostId.equals(keepSelection)) {
                    labelToRestore = label;
                }
            }

            if (labelToRestore != null) {
                chatList.setSelectedValue(labelToRestore, true);
            } else if (keepSelection == null) {
                chatList.clearSelection();
            }
        } finally {
            updatingChatsList = false;
        }
    }

    private String formatChatLabel(PeerStatus status) {
        String prefix = unreadChats.contains(status.peer.hostId) ? "[NEW] " : "";
        return prefix + (status.online ? "[ON] " : "[OFF] ") + status.peer.hostId;
    }

    private void discoverFromConfig() {
        PeerAddress peer = Main.parsePeer(node.getConfig().bootstrapPeer);

        if (peer == null) {
            JOptionPane.showMessageDialog(frame, "Set Bootstrap peer in Settings first.");
            return;
        }

        if (node.discoverPeer(peer)) {
            appendLog("[system] Discovery started with " + peer);
        } else {
            JOptionPane.showMessageDialog(frame, "Bootstrap peer is not reachable.");
        }
    }

    private void sendCurrentText() {
        String text = textField.getText().trim();

        if (selectedChatId == null || selectedChatId.isBlank()) {
            JOptionPane.showMessageDialog(frame, "Select a chat first.");
            return;
        }

        if (text.isEmpty()) {
            return;
        }

        node.sendMessage(selectedChatId, text);
        textField.setText("");
        textField.requestFocusInWindow();
    }

    private void updateDeliveryLine(DeliveryTracker.DeliveryRecord record) {
        String chatId = messageIdToChatId.get(record.messageId);

        if (chatId == null) {
            chatId = peerFor(record.fromId, record.toId);
            messageIdToChatId.put(record.messageId, chatId);
        }

        List<ChatLine> lines = ensureChat(chatId);
        ChatLine line = findLine(lines, record.messageId);

        if (line == null) {
            line = new ChatLine(
                    record.messageId,
                    record.fromId,
                    record.toId,
                    record.text,
                    record.status,
                    TIME_FORMAT.format(Instant.ofEpochMilli(record.timestamp)),
                    copyRoute(record.route));
            lines.add(line);
        } else {
            line.status = record.status;
            line.route = copyRoute(record.route);
        }

        if (chatId.equals(selectedChatId)) {
            renderSelectedChat();
        }
    }

    private void addLineToChat(String chatId, ChatLine line, boolean incoming) {
        ensureChat(chatId).add(line);

        if (line.messageId != null && !line.messageId.isBlank()) {
            messageIdToChatId.put(line.messageId, chatId);
        }

        if (incoming && !chatId.equals(selectedChatId)) {
            unreadChats.add(chatId);
            refreshChatsList();
        }

        if (chatId.equals(selectedChatId)) {
            renderSelectedChat();
        }
    }

    private List<ChatLine> ensureChat(String chatId) {
        return chats.computeIfAbsent(chatId, key -> new ArrayList<>());
    }

    private ChatLine findLine(List<ChatLine> lines, String messageId) {
        if (messageId == null || messageId.isBlank()) {
            return null;
        }

        for (ChatLine line : lines) {
            if (messageId.equals(line.messageId)) {
                return line;
            }
        }

        return null;
    }

    private String peerFor(String fromId, String toId) {
        return myId.equals(fromId) ? toId : fromId;
    }

    private List<String> copyRoute(List<String> route) {
        return route == null ? new ArrayList<>() : new ArrayList<>(route);
    }

    private void renderSelectedChat() {
        if (selectedChatId == null) {
            chatArea.setText("");
            return;
        }

        List<String> lines = new ArrayList<>();

        for (ChatLine line : ensureChat(selectedChatId)) {
            lines.add(formatChatLine(line));
        }

        chatArea.setText(String.join(System.lineSeparator(), lines));
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }

    private String formatChatLine(ChatLine line) {
        String prefix = node.getConfig().showDeliveryStatus ? statusSymbol(line.status) + " " : "";
        String result = prefix
                + "["
                + line.time
                + "] "
                + line.fromId
                + " -> "
                + line.toId
                + ": "
                + line.text;

        if (showRouteBox.isSelected() && line.route != null && !line.route.isEmpty()) {
            result += " (" + String.join("->", line.route) + ")";
        }

        return result;
    }

    private String statusSymbol(String status) {
        if (DeliveryTracker.STATUS_DELIVERED.equals(status)) {
            return "OK";
        }

        if (DeliveryTracker.STATUS_FAILED.equals(status)) {
            return "X";
        }

        if (DeliveryTracker.STATUS_NO_ACK.equals(status)) {
            return "?";
        }

        if (DeliveryTracker.STATUS_WAITING_FOR_PEER.equals(status)) {
            return "WAIT";
        }

        if (DeliveryTracker.STATUS_QUEUED.equals(status)) {
            return "QUEUE";
        }

        return "...";
    }

    private void appendLog(String text) {
        if (!node.getConfig().showSystemLog) {
            return;
        }

        SwingUtilities.invokeLater(() -> {
            logArea.append(text + System.lineSeparator());

            int extra = logArea.getDocument().getLength() - MAX_LOG_CHARS;
            if (extra > 0) {
                logArea.replaceRange("", 0, extra);
            }

            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    static class ChatLine {
        final String messageId;
        final String fromId;
        final String toId;
        final String text;
        String status;
        final String time;
        List<String> route;

        ChatLine(
                String messageId,
                String fromId,
                String toId,
                String text,
                String status,
                String time,
                List<String> route) {
            this.messageId = messageId == null ? "" : messageId;
            this.fromId = fromId;
            this.toId = toId;
            this.text = text;
            this.status = status;
            this.time = time;
            this.route = route == null ? new ArrayList<>() : route;
        }
    }
}
