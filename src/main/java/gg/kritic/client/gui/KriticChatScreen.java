package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.social.KriticSocialClient;
import gg.kritic.client.social.KriticSocialClient.ChatMsg;
import gg.kritic.client.social.KriticSocialClient.ChatUser;
import gg.kritic.client.social.KriticSocialClient.GroupInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Global Kritic Client "Chat With Friends" overlay modeled directly after the user's reference:
 *  - Dark slate header (#252A33) with crisp cyan active borders
 *  - Slate-blue chat body (#3D4E68) with green-named player tags, timestamps, and pixel avatars
 *  - 4 sections: Public Channels | Private Messages | Friends | Group Chats
 *  - Works across different servers, regions, and even on the Minecraft Home Screen.
 */
public class KriticChatScreen extends Screen {
    private enum Section { PUBLIC, DM, FRIENDS, GROUPS }

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);

    private static final int OUTER_BG = 0xFF2B323D;
    private static final int HEADER_BG = 0xFF232831;
    private static final int BODY_BG = 0xFF3E4E68;
    private static final int TAB_IDLE = 0xFF2E3542;
    private static final int TAB_BORDER_ACTIVE = 0xFF22A6C9;
    private static final int TAB_BORDER_IDLE = 0xFF434C5C;
    private static final int INPUT_BG = 0xFF20252E;
    private static final int NAME_GREEN = 0xFF22E06B;
    private static final int ONLINE_DOT = 0xFF22C55E;
    private static final int OFFLINE_DOT = 0xFF6B7280;
    private static final int TEXT = 0xFFF3F6FA;
    private static final int MUTED = 0xFF9FB0C8;

    private final KriticConfig config;
    private final Screen parent;

    private Section section = Section.PUBLIC;
    private String activeChannel = "general";
    private String activeDmFriend = "";
    private String activeGroupId = "";
    private double scrollOffset = 0;

    private EditBox messageBox;
    private EditBox friendInputBox;
    private EditBox groupNameBox;
    private final Set<String> selectedGroupMembers = new HashSet<>();

    private int winX, winY, winW, winH;

    public KriticChatScreen(KriticConfig config, Screen parent) {
        super(Component.literal("Chat With Friends"));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        computeBounds();

        messageBox = new EditBox(this.font, winX + 10, winY + winH - 30, winW - 54, 22, Component.literal("Message"));
        messageBox.setMaxLength(240);
        messageBox.setHint(Component.literal("Type a message..."));
        addRenderableWidget(messageBox);

        friendInputBox = new EditBox(this.font, winX + 10, winY + 60, winW - 110, 20, Component.literal("Username"));
        friendInputBox.setMaxLength(20);
        friendInputBox.setHint(Component.literal("Enter Kritic username to add..."));
        addRenderableWidget(friendInputBox);

        groupNameBox = new EditBox(this.font, winX + 10, winY + 60, winW - 110, 20, Component.literal("Group name"));
        groupNameBox.setMaxLength(28);
        groupNameBox.setHint(Component.literal("New group chat name..."));
        addRenderableWidget(groupNameBox);

        syncWidgetVisibility();
        KriticSocialClient.sendHeartbeatAsync(config);
        pollActive(true);
    }

    private void computeBounds() {
        winW = Math.min(this.width - 28, 520);
        winH = Math.min(this.height - 28, 336);
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;
    }

    private void syncWidgetVisibility() {
        boolean showMsg = section == Section.PUBLIC || section == Section.DM || section == Section.GROUPS;
        if (section == Section.DM && activeDmFriend.isEmpty()) showMsg = false;
        if (section == Section.GROUPS && activeGroupId.isEmpty()) showMsg = false;

        messageBox.visible = showMsg;
        messageBox.active = showMsg;
        messageBox.setX(winX + 10);
        messageBox.setY(winY + winH - 30);
        messageBox.setWidth(winW - 52);

        friendInputBox.visible = section == Section.FRIENDS;
        friendInputBox.active = section == Section.FRIENDS;
        friendInputBox.setX(winX + 10);
        friendInputBox.setY(winY + 60);
        friendInputBox.setWidth(winW - 116);

        groupNameBox.visible = section == Section.GROUPS && activeGroupId.isEmpty();
        groupNameBox.active = groupNameBox.visible;
        groupNameBox.setX(winX + 10);
        groupNameBox.setY(winY + 60);
        groupNameBox.setWidth(winW - 116);
    }

    private void pollActive(boolean force) {
        if (section == Section.PUBLIC) {
            KriticSocialClient.pollAsync(config, "public", activeChannel, force);
        } else if (section == Section.DM && !activeDmFriend.isEmpty()) {
            KriticSocialClient.pollAsync(config, "dm", activeDmFriend, force);
        } else if (section == Section.GROUPS && !activeGroupId.isEmpty()) {
            KriticSocialClient.pollAsync(config, "group", activeGroupId, force);
        } else {
            KriticSocialClient.pollAsync(config, null, null, force);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xAA0C1017);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        computeBounds();
        syncWidgetVisibility();
        pollActive(false);

        // Outer shell matching reference
        drawBox(g, winX, winY, winW, winH, OUTER_BG, 0xFF4F5D73);

        // Top Header bar
        g.fill(winX + 1, winY + 1, winX + winW - 1, winY + 34, HEADER_BG);
        g.fill(winX + 1, winY + 34, winX + winW - 1, winY + 35, 0xFF1D222B);

        // 4 top section tabs matching user request
        Section[] secs = {Section.PUBLIC, Section.DM, Section.FRIENDS, Section.GROUPS};
        String[] labels = {"Public Channels", "Private Messages", "Friends", "Group Chats"};
        int tabAreaW = winW - 44;
        int gap = 5;
        int tabW = (tabAreaW - gap * (secs.length - 1)) / secs.length;
        int tx = winX + 8;
        for (int i = 0; i < secs.length; i++) {
            boolean active = section == secs[i];
            boolean hover = hit(mouseX, mouseY, tx, winY + 6, tabW, 22);
            drawBox(g, tx, winY + 6, tabW, 22, active ? 0xFF313B4B : (hover ? 0xFF343C4A : TAB_IDLE),
                    active ? TAB_BORDER_ACTIVE : TAB_BORDER_IDLE);
            String lbl = font.plainSubstrByWidth(labels[i], tabW - 6);
            int badgeCount = secs[i] == Section.FRIENDS ? KriticSocialClient.getIncomingRequests().size() : 0;
            g.text(font, lbl, tx + (tabW - font.width(lbl)) / 2, winY + 13, active ? TEXT : MUTED, active);
            if (badgeCount > 0) {
                g.fill(tx + tabW - 10, winY + 8, tx + tabW - 3, winY + 15, 0xFFEF4444);
            }
            tx += tabW + gap;
        }

        // Close X
        int cx = winX + winW - 28;
        drawBox(g, cx, winY + 6, 20, 22, hit(mouseX, mouseY, cx, winY + 6, 20, 22) ? 0xFFBE2A52 : TAB_IDLE, TAB_BORDER_IDLE);
        g.text(font, "×", cx + 7, winY + 13, TEXT, false);

        // Sub-header strip (active channel / status bar)
        g.fill(winX + 1, winY + 35, winX + winW - 1, winY + 55, 0xFF28313E);
        g.fill(winX + 1, winY + 55, winX + winW - 1, winY + 56, 0xFF1F2733);
        String conn = KriticSocialClient.getConnectionStatus();
        int connCol = KriticSocialClient.isConnected() ? ONLINE_DOT : 0xFFF59E0B;
        g.fill(winX + winW - font.width(conn) - 18, winY + 42, winX + winW - font.width(conn) - 12, winY + 48, connCol);
        g.text(font, conn, winX + winW - font.width(conn) - 8, winY + 41, MUTED, false);

        // Body background (#3E4E68 exact reference slate-blue)
        int bodyTop = winY + 56;
        int bodyBottom = winY + winH - 36;
        g.fill(winX + 1, bodyTop, winX + winW - 1, winY + winH - 1, BODY_BG);

        if (section == Section.PUBLIC) {
            renderPublicSubBar(g, mouseX, mouseY);
            renderMessages(g, bodyTop + 4, bodyBottom, "#" + activeChannel);
        } else if (section == Section.DM) {
            renderDmSubBar(g, mouseX, mouseY);
            if (activeDmFriend.isEmpty()) {
                renderFriendsPicker(g, bodyTop + 8, bodyBottom);
            } else {
                renderMessages(g, bodyTop + 4, bodyBottom, "@" + activeDmFriend);
            }
        } else if (section == Section.FRIENDS) {
            g.text(font, "Add Friends & Online Kritic Users", winX + 10, winY + 41, TEXT, true);
            renderFriendsSection(g, mouseX, mouseY, bodyTop + 30, winY + winH - 10);
        } else {
            renderGroupsSubBar(g, mouseX, mouseY);
            if (activeGroupId.isEmpty()) {
                renderCreateGroupView(g, mouseX, mouseY, bodyTop + 30, winY + winH - 10);
            } else {
                renderMessages(g, bodyTop + 4, bodyBottom, groupNameOf(activeGroupId));
            }
        }

        // Send button when message input is shown
        if (messageBox.visible) {
            int sx = winX + winW - 36;
            int sy = winY + winH - 30;
            boolean sHover = hit(mouseX, mouseY, sx, sy, 26, 22);
            drawBox(g, sx, sy, 26, 22, sHover ? 0xFF334155 : INPUT_BG, TAB_BORDER_ACTIVE);
            g.text(font, "➤", sx + 8, sy + 7, TEXT, true);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void renderPublicSubBar(GuiGraphicsExtractor g, int mx, int my) {
        int x = winX + 8;
        for (String ch : KriticSocialClient.getChannels()) {
            boolean active = ch.equalsIgnoreCase(activeChannel);
            String label = "#" + ch;
            int w = font.width(label) + 14;
            drawBox(g, x, winY + 38, w, 14, active ? 0xFF5FA8B8 : 0xFF323C4C, active ? 0xFFFFFFFF : 0xFF475569);
            g.text(font, label, x + 7, winY + 41, active ? 0xFF0E1722 : TEXT, active);
            x += w + 5;
        }
    }

    private void renderDmSubBar(GuiGraphicsExtractor g, int mx, int my) {
        int x = winX + 8;
        String backTxt = activeDmFriend.isEmpty() ? "Choose a friend below" : "← Back  |  DM: " + activeDmFriend;
        int w = font.width(backTxt) + 12;
        drawBox(g, x, winY + 38, w, 14, 0xFF323C4C, activeDmFriend.isEmpty() ? 0xFF475569 : TAB_BORDER_ACTIVE);
        g.text(font, backTxt, x + 6, winY + 41, TEXT, false);
    }

    private void renderGroupsSubBar(GuiGraphicsExtractor g, int mx, int my) {
        int x = winX + 8;
        String newTxt = "+ New Group";
        int nw = font.width(newTxt) + 12;
        boolean creating = activeGroupId.isEmpty();
        drawBox(g, x, winY + 38, nw, 14, creating ? 0xFF5FA8B8 : 0xFF323C4C, creating ? 0xFFFFFFFF : 0xFF475569);
        g.text(font, newTxt, x + 6, winY + 41, creating ? 0xFF0E1722 : TEXT, true);
        x += nw + 5;
        for (GroupInfo grp : KriticSocialClient.getGroups()) {
            if (x > winX + winW - 150) break;
            boolean active = grp.id().equals(activeGroupId);
            String label = font.plainSubstrByWidth(grp.name(), 68);
            int w = font.width(label) + 12;
            drawBox(g, x, winY + 38, w, 14, active ? 0xFF5FA8B8 : 0xFF323C4C, active ? 0xFFFFFFFF : 0xFF475569);
            g.text(font, label, x + 6, winY + 41, active ? 0xFF0E1722 : TEXT, active);
            x += w + 4;
        }
    }

    private void renderMessages(GuiGraphicsExtractor g, int top, int bottom, String emptyTitle) {
        List<ChatMsg> msgs = KriticSocialClient.getActiveMessages();
        g.fill(winX + 8, bottom, winX + winW - 8, bottom + 1, 0x44000000);

        if (msgs.isEmpty()) {
            String msg = KriticSocialClient.isConnected()
                    ? "No messages in " + emptyTitle + " yet — say hello!"
                    : "Waiting for Kritic Chat server (" + KriticSocialClient.getConnectionStatus() + ")";
            g.text(font, font.plainSubstrByWidth(msg, winW - 30), winX + 16, top + 18, MUTED, false);
            return;
        }

        int viewH = bottom - top;
        int rowH = 28;
        int contentH = msgs.size() * rowH;
        double maxScroll = Math.max(0, contentH - viewH);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        g.enableScissor(winX + 6, top, winX + winW - 6, bottom);
        int startY = bottom - contentH + (int) Math.round(scrollOffset);
        for (ChatMsg m : msgs) {
            if (startY + rowH < top) { startY += rowH; continue; }
            if (startY > bottom) break;

            // Pixel head avatar badge matching reference screenshot
            int avX = winX + 12;
            int avY = startY + 4;
            int nameColor = m.from().equalsIgnoreCase(KriticSocialClient.currentUsername()) ? NAME_GREEN : 0xFF7DD3FC;
            drawAvatarBadge(g, avX, avY, m.from());

            String timeStr = m.ts() > 0
                    ? "Today at " + TIME_FMT.format(Instant.ofEpochMilli(m.ts()).atZone(ZoneId.systemDefault()))
                    : "";
            g.text(font, m.from(), avX + 20, startY + 4, nameColor, true);
            g.text(font, timeStr, avX + 26 + font.width(m.from()), startY + 4, MUTED, false);
            g.text(font, font.plainSubstrByWidth(m.text(), winW - 56), avX + 20, startY + 15, TEXT, false);
            startY += rowH;
        }
        g.disableScissor();
    }

    private void renderFriendsPicker(GuiGraphicsExtractor g, int top, int bottom) {
        List<ChatUser> friends = KriticSocialClient.getFriends();
        if (friends.isEmpty()) {
            g.text(font, "No friends added yet — open the Friends tab to add Kritic players!", winX + 14, top + 16, MUTED, false);
            return;
        }
        int y = top;
        for (ChatUser f : friends) {
            if (y + 28 > bottom) break;
            drawBox(g, winX + 12, y, winW - 24, 24, 0xFF2D384B, 0xFF4C5E7A);
            g.fill(winX + 20, y + 9, winX + 26, y + 15, f.online() ? ONLINE_DOT : OFFLINE_DOT);
            g.text(font, f.name() + "  [" + f.region() + "]", winX + 32, y + 8, TEXT, true);
            String st = f.online() ? f.status() : "Offline";
            g.text(font, st, winX + winW - 20 - font.width(st), y + 8, f.online() ? ONLINE_DOT : MUTED, false);
            y += 28;
        }
    }

    private void renderFriendsSection(GuiGraphicsExtractor g, int mx, int my, int top, int bottom) {
        // Send request button next to friendInputBox
        int bx = winX + winW - 100;
        drawBox(g, bx, winY + 60, 90, 20, 0xFF29B06B, 0xFF29B06B);
        g.text(font, "SEND REQUEST", bx + (90 - font.width("SEND REQUEST")) / 2, winY + 66, TEXT, true);

        int y = top;
        List<String> inc = KriticSocialClient.getIncomingRequests();
        if (!inc.isEmpty()) {
            g.text(font, "INCOMING REQUESTS (" + inc.size() + ")", winX + 12, y, 0xFFFACC15, true);
            y += 13;
            for (String from : inc) {
                if (y + 24 > bottom) break;
                drawBox(g, winX + 10, y, winW - 20, 22, 0xFF2B3547, 0xFFFACC15);
                g.text(font, from + " wants to be friends", winX + 18, y + 7, TEXT, true);
                drawBox(g, winX + winW - 118, y + 3, 50, 16, 0xFF29B06B, 0xFF29B06B);
                g.text(font, "ACCEPT", winX + winW - 118 + 8, y + 7, TEXT, true);
                drawBox(g, winX + winW - 62, y + 3, 46, 16, 0xFFBE2A52, 0xFFBE2A52);
                g.text(font, "DENY", winX + winW - 62 + 11, y + 7, TEXT, true);
                y += 26;
            }
            y += 4;
        }

        g.text(font, "ALL KRITIC USERS (" + KriticSocialClient.getAllUsers().size() + ")", winX + 12, y, MUTED, true);
        y += 13;
        String me = KriticSocialClient.currentUsername();
        Set<String> friendNames = new HashSet<>();
        for (ChatUser f : KriticSocialClient.getFriends()) friendNames.add(f.name().toLowerCase(Locale.ROOT));
        Set<String> pendingOut = new HashSet<>();
        for (String o : KriticSocialClient.getOutgoingRequests()) pendingOut.add(o.toLowerCase(Locale.ROOT));

        for (ChatUser u : KriticSocialClient.getAllUsers()) {
            if (y + 24 > bottom) break;
            if (u.name().equalsIgnoreCase(me)) continue;
            drawBox(g, winX + 10, y, winW - 20, 22, 0xFF2D384B, 0xFF4C5E7A);
            g.fill(winX + 18, y + 8, winX + 24, y + 14, u.online() ? ONLINE_DOT : OFFLINE_DOT);
            g.text(font, u.name() + " · " + u.region(), winX + 30, y + 7, TEXT, true);
            String st = u.online() ? u.status() : "Offline";
            g.text(font, st, winX + winW - 165 - font.width(st), y + 7, u.online() ? ONLINE_DOT : MUTED, false);

            String lk = u.name().toLowerCase(Locale.ROOT);
            int actX = winX + winW - 86;
            if (friendNames.contains(lk)) {
                drawBox(g, actX, y + 3, 70, 16, TAB_BORDER_ACTIVE, TAB_BORDER_ACTIVE);
                g.text(font, "MESSAGE", actX + (70 - font.width("MESSAGE")) / 2, y + 7, TEXT, true);
            } else if (pendingOut.contains(lk)) {
                drawBox(g, actX, y + 3, 70, 16, 0xFF475569, 0xFF64748B);
                g.text(font, "PENDING", actX + (70 - font.width("PENDING")) / 2, y + 7, MUTED, false);
            } else {
                drawBox(g, actX, y + 3, 70, 16, 0xFF29B06B, 0xFF29B06B);
                g.text(font, "+ ADD", actX + (70 - font.width("+ ADD")) / 2, y + 7, TEXT, true);
            }
            y += 26;
        }
    }

    private void renderCreateGroupView(GuiGraphicsExtractor g, int mx, int my, int top, int bottom) {
        int bx = winX + winW - 100;
        drawBox(g, bx, winY + 60, 90, 20, 0xFF29B06B, 0xFF29B06B);
        g.text(font, "CREATE", bx + (90 - font.width("CREATE")) / 2, winY + 66, TEXT, true);

        g.text(font, "Select friends to include:", winX + 12, top, MUTED, true);
        int y = top + 14;
        for (ChatUser f : KriticSocialClient.getFriends()) {
            if (y + 24 > bottom) break;
            boolean sel = selectedGroupMembers.contains(f.name());
            drawBox(g, winX + 10, y, winW - 20, 22, sel ? 0xFF29566B : 0xFF2D384B, sel ? TAB_BORDER_ACTIVE : 0xFF4C5E7A);
            g.text(font, (sel ? "☑ " : "☐ ") + f.name() + " (" + (f.online() ? "Online" : "Offline") + ")", winX + 18, y + 7, TEXT, sel);
            y += 26;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() != 0) return false;
        double mx = event.x();
        double my = event.y();

        // Top close
        if (hit(mx, my, winX + winW - 28, winY + 6, 20, 22)) {
            onClose();
            return true;
        }

        // Top 4 section tabs
        Section[] secs = {Section.PUBLIC, Section.DM, Section.FRIENDS, Section.GROUPS};
        int tabW = (winW - 44 - 15) / 4;
        int tx = winX + 8;
        for (Section s : secs) {
            if (hit(mx, my, tx, winY + 6, tabW, 22)) {
                section = s;
                scrollOffset = 0;
                pollActive(true);
                return true;
            }
            tx += tabW + 5;
        }

        // Send button
        if (messageBox.visible && hit(mx, my, winX + winW - 36, winY + winH - 30, 26, 22)) {
            submitMessage();
            return true;
        }

        int bodyTop = winY + 56;
        int bodyBottom = winY + winH - 36;

        if (section == Section.PUBLIC) {
            int x = winX + 8;
            for (String ch : KriticSocialClient.getChannels()) {
                int w = font.width("#" + ch) + 14;
                if (hit(mx, my, x, winY + 38, w, 14)) {
                    activeChannel = ch;
                    scrollOffset = 0;
                    pollActive(true);
                    return true;
                }
                x += w + 5;
            }
        } else if (section == Section.DM) {
            if (!activeDmFriend.isEmpty() && hit(mx, my, winX + 8, winY + 38, 120, 14)) {
                activeDmFriend = "";
                return true;
            }
            if (activeDmFriend.isEmpty()) {
                int y = bodyTop + 8;
                for (ChatUser f : KriticSocialClient.getFriends()) {
                    if (hit(mx, my, winX + 12, y, winW - 24, 24)) {
                        activeDmFriend = f.name();
                        scrollOffset = 0;
                        pollActive(true);
                        return true;
                    }
                    y += 28;
                }
            }
        } else if (section == Section.FRIENDS) {
            if (hit(mx, my, winX + winW - 100, winY + 60, 90, 20)) {
                KriticSocialClient.sendFriendRequestAsync(config, friendInputBox.getValue());
                friendInputBox.setValue("");
                return true;
            }
            int y = bodyTop + 30;
            List<String> inc = KriticSocialClient.getIncomingRequests();
            if (!inc.isEmpty()) {
                y += 13;
                for (String from : inc) {
                    if (hit(mx, my, winX + winW - 118, y + 3, 50, 16)) {
                        KriticSocialClient.respondFriendRequestAsync(config, from, true);
                        return true;
                    }
                    if (hit(mx, my, winX + winW - 62, y + 3, 46, 16)) {
                        KriticSocialClient.respondFriendRequestAsync(config, from, false);
                        return true;
                    }
                    y += 26;
                }
                y += 4;
            }
            y += 13;
            String me = KriticSocialClient.currentUsername();
            Set<String> friendNames = new HashSet<>();
            for (ChatUser f : KriticSocialClient.getFriends()) friendNames.add(f.name().toLowerCase(Locale.ROOT));
            for (ChatUser u : KriticSocialClient.getAllUsers()) {
                if (u.name().equalsIgnoreCase(me)) continue;
                int actX = winX + winW - 86;
                if (hit(mx, my, actX, y + 3, 70, 16)) {
                    if (friendNames.contains(u.name().toLowerCase(Locale.ROOT))) {
                        section = Section.DM;
                        activeDmFriend = u.name();
                        pollActive(true);
                    } else {
                        KriticSocialClient.sendFriendRequestAsync(config, u.name());
                    }
                    return true;
                }
                y += 26;
            }
        } else {
            int x = winX + 8;
            int nw = font.width("+ New Group") + 12;
            if (hit(mx, my, x, winY + 38, nw, 14)) {
                activeGroupId = "";
                return true;
            }
            x += nw + 5;
            for (GroupInfo grp : KriticSocialClient.getGroups()) {
                String label = font.plainSubstrByWidth(grp.name(), 68);
                int w = font.width(label) + 12;
                if (hit(mx, my, x, winY + 38, w, 14)) {
                    activeGroupId = grp.id();
                    scrollOffset = 0;
                    pollActive(true);
                    return true;
                }
                x += w + 4;
            }
            if (activeGroupId.isEmpty()) {
                if (hit(mx, my, winX + winW - 100, winY + 60, 90, 20)) {
                    String gn = groupNameBox.getValue().trim();
                    if (!gn.isEmpty()) {
                        KriticSocialClient.createGroupAsync(config, gn, new ArrayList<>(selectedGroupMembers));
                        groupNameBox.setValue("");
                        selectedGroupMembers.clear();
                    }
                    return true;
                }
                int y = bodyTop + 44;
                for (ChatUser f : KriticSocialClient.getFriends()) {
                    if (hit(mx, my, winX + 10, y, winW - 20, 22)) {
                        if (!selectedGroupMembers.remove(f.name())) selectedGroupMembers.add(f.name());
                        return true;
                    }
                    y += 26;
                }
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER && messageBox.visible && messageBox.isFocused()) {
            submitMessage();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double hAmount, double vAmount) {
        scrollOffset += vAmount * 22.0;
        return true;
    }

    private void submitMessage() {
        String txt = messageBox.getValue().trim();
        if (txt.isEmpty()) return;
        if (section == Section.PUBLIC) {
            KriticSocialClient.sendMessageAsync(config, "public", activeChannel, txt, null);
        } else if (section == Section.DM && !activeDmFriend.isEmpty()) {
            KriticSocialClient.sendMessageAsync(config, "dm", activeDmFriend, txt, null);
        } else if (section == Section.GROUPS && !activeGroupId.isEmpty()) {
            KriticSocialClient.sendMessageAsync(config, "group", activeGroupId, txt, null);
        }
        messageBox.setValue("");
        scrollOffset = 0;
    }

    private String groupNameOf(String id) {
        for (GroupInfo g : KriticSocialClient.getGroups()) {
            if (g.id().equals(id)) return g.name();
        }
        return "Group";
    }

    private void drawAvatarBadge(GuiGraphicsExtractor g, int x, int y, String name) {
        int hash = Math.abs(name.hashCode());
        int skin = 0xFF000000 | ((hash & 0x7F7F7F) | 0x305060);
        g.fill(x, y, x + 16, y + 16, skin);
        g.fill(x, y, x + 16, y + 1, 0xFF22E06B);
        g.fill(x, y + 15, x + 16, y + 16, 0xFF22E06B);
        g.fill(x, y, x + 1, y + 16, 0xFF22E06B);
        g.fill(x + 15, y, x + 16, y + 16, 0xFF22E06B);
        String ch = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        g.text(font, ch, x + 5, y + 4, 0xFFFFFFFF, true);
    }

    private void drawBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
