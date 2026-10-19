package dev.penguteams.core.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.KeyModifiers;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * Single-line text input. Click to focus; supports selection (shift + arrows / click), word jumps
 * (ctrl), clipboard, Home/End, right-click to clear. Text failing {@link #isValid} is drawn red; with
 * {@link #setStrictValidity strict validity} invalid edits are rejected outright.
 */
public class TextBox extends Widget implements IFocusableWidget {
    private static final int PAD = 4;

    public Color4I textColor = Color4I.empty();
    public String ghostText = "";
    private boolean focused = false;
    private String text = "";
    private int scroll;
    private int cursor;
    private int anchor;
    private boolean validText = true;
    private int maxLength = 1024;
    private Predicate<String> filter = Objects::nonNull;
    @Nullable
    private Component label;
    private Color4I labelColor = Color4I.WHITE;
    private boolean strictValidity = false;

    public TextBox(Panel parent) {
        super(parent);
    }

    @Override
    public void setWidth(int w) {
        super.setWidth(w);
        keepCursorVisible();
    }

    @Override
    public final boolean isFocused() {
        return focused;
    }

    @Override
    public final void setFocused(boolean f) {
        if (focused != f) {
            focused = f;
            if (f) {
                getGui().setFocusedWidget(this);
            }
        }
    }

    public void setStrictValidity(boolean v) {
        strictValidity = v;
    }

    public void setFilter(Predicate<String> f) {
        filter = f;
    }

    /** A small label drawn above the box. */
    public void setLabel(@Nullable Component c) {
        label = c;
    }

    public final String getText() {
        return text;
    }

    public final void setText(String s) {
        setText(s, true);
    }

    /** Replaces the text (if the filter accepts it) and puts the cursor at the end. */
    public void setText(String s, boolean triggerChange) {
        if (!filter.test(s)) {
            return;
        }
        text = s.length() > maxLength ? s.substring(0, maxLength) : s;
        validText = isValid(text);
        cursor = text.length();
        anchor = cursor;
        keepCursorVisible();
        if (triggerChange) {
            onTextChanged();
        }
    }

    public String getSelectedText() {
        return text.substring(Math.min(cursor, anchor), Math.max(cursor, anchor));
    }

    public int getCursorPos() {
        return cursor;
    }

    public void setCursorPos(int pos) {
        cursor = Mth.clamp(pos, 0, text.length());
        keepCursorVisible();
    }

    /** Moves by {@code delta} code points. */
    public void moveCursor(int delta, boolean extendSelection) {
        moveCursorTo(offsetByCodePoints(cursor, delta), extendSelection);
    }

    private int offsetByCodePoints(int from, int delta) {
        int pos = from;
        if (delta > 0) {
            for (int i = 0; i < delta && pos < text.length(); i++) {
                pos += Character.isHighSurrogate(text.charAt(pos)) && pos + 1 < text.length() ? 2 : 1;
            }
        } else {
            for (int i = 0; i < -delta && pos > 0; i++) {
                pos -= pos > 1 && Character.isLowSurrogate(text.charAt(pos - 1)) ? 2 : 1;
            }
        }
        return pos;
    }

    public void moveCursorTo(int pos, boolean extendSelection) {
        setCursorPos(pos);
        if (!extendSelection) {
            anchor = cursor;
        }
    }

    public void moveCursorToStart(boolean extendSelection) {
        moveCursorTo(0, extendSelection);
    }

    public void moveCursorToEnd(boolean extendSelection) {
        moveCursorTo(text.length(), extendSelection);
    }

    public void setSelectionPos(int pos) {
        anchor = Mth.clamp(pos, 0, text.length());
    }

    /** Replaces the selection with {@code s} (sanitised and truncated to the max length). */
    public void insertText(String s) {
        int from = Math.min(cursor, anchor);
        int to = Math.max(cursor, anchor);
        String clean = StringUtil.filterText(s);
        int room = maxLength - (text.length() - (to - from));
        if (room <= 0 && !clean.isEmpty()) {
            return;
        }
        if (clean.length() > room) {
            int cut = room;
            if (cut > 0 && Character.isHighSurrogate(clean.charAt(cut - 1))) {
                cut--;
            }
            clean = clean.substring(0, Math.max(0, cut));
        }
        String next = new StringBuilder(text).replace(from, to, clean).toString();
        if (next.equals(text) || !filter.test(next)) {
            return;
        }
        boolean nextValid = isValid(next);
        if (strictValidity && !nextValid) {
            return;
        }
        text = next;
        validText = nextValid;
        cursor = from + clean.length();
        anchor = cursor;
        keepCursorVisible();
        onTextChanged();
    }

    /** Position after skipping {@code count} words (negative = backwards). */
    public int getWordPosition(int count) {
        int pos = cursor;
        for (int i = 0; i < Math.abs(count); i++) {
            if (count > 0) {
                while (pos < text.length() && text.charAt(pos) != ' ') {
                    pos++;
                }
                while (pos < text.length() && text.charAt(pos) == ' ') {
                    pos++;
                }
            } else {
                while (pos > 0 && text.charAt(pos - 1) == ' ') {
                    pos--;
                }
                while (pos > 0 && text.charAt(pos - 1) != ' ') {
                    pos--;
                }
            }
        }
        return pos;
    }

    /** Return false to make the box read-only. */
    public boolean allowInput() {
        return true;
    }

    private void delete(int count) {
        if (isCtrlKeyDown()) {
            deleteWords(count);
        } else {
            deleteChars(count);
        }
    }

    public void deleteWords(int count) {
        deleteCharsToPos(getWordPosition(count));
    }

    public void deleteChars(int count) {
        deleteCharsToPos(offsetByCodePoints(cursor, count));
    }

    /** Deletes the selection if there is one, else the text between the cursor and {@code pos}. */
    public void deleteCharsToPos(int pos) {
        if (text.isEmpty()) {
            return;
        }
        if (anchor != cursor) {
            insertText("");
            return;
        }
        int from = Math.min(pos, cursor);
        int to = Math.max(pos, cursor);
        if (from == to) {
            return;
        }
        String next = new StringBuilder(text).delete(from, to).toString();
        if (!filter.test(next)) {
            return;
        }
        boolean nextValid = isValid(next);
        if (strictValidity && !nextValid) {
            return;
        }
        text = next;
        validText = nextValid;
        cursor = from;
        anchor = from;
        keepCursorVisible();
        onTextChanged();
    }

    private Font font() {
        return getGui().getTheme().getFont();
    }

    private int innerWidth() {
        return Math.max(1, width - PAD * 2);
    }

    private void keepCursorVisible() {
        if (parent == null) {
            return;
        }
        Font font = font();
        scroll = Mth.clamp(scroll, 0, text.length());
        if (cursor < scroll) {
            scroll = cursor;
        }
        while (scroll < cursor && font.width(text.substring(scroll, cursor)) > innerWidth()) {
            scroll++;
        }
        // pull back if there's room to show more text on the left
        while (scroll > 0 && font.width(text.substring(scroll - 1)) <= innerWidth()) {
            scroll--;
        }
    }

    private int indexAtX(int localX) {
        String visible = font().plainSubstrByWidth(text.substring(scroll), Math.max(0, localX));
        return scroll + visible.length();
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (!allowInput() || !isMouseOver()) {
            setFocused(false);
            return false;
        }
        setFocused(true);
        if (button.isLeft()) {
            int idx = indexAtX(getMouseX() - getX() - PAD);
            if (isShiftKeyDown()) {
                setCursorPos(idx);
            } else {
                moveCursorTo(idx, false);
            }
        } else if (button.isRight() && !text.isEmpty()) {
            setText("");
        }
        return true;
    }

    @Override
    public boolean mouseDoubleClicked(MouseButton button) {
        if (allowInput() && isMouseOver() && button.isLeft()) {
            anchor = 0;
            setCursorPos(text.length());
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(Key key) {
        if (!allowInput() || !isFocused()) {
            return false;
        }
        if (key.selectAll()) {
            anchor = 0;
            setCursorPos(text.length());
            return true;
        }
        if (key.copy()) {
            setClipboardString(getSelectedText());
            return true;
        }
        if (key.paste()) {
            insertText(getClipboardString());
            return true;
        }
        if (key.cut()) {
            setClipboardString(getSelectedText());
            insertText("");
            return true;
        }
        boolean shift = isShiftKeyDown();
        switch (key.keyCode) {
            case GLFW.GLFW_KEY_ESCAPE -> setFocused(false);
            case GLFW.GLFW_KEY_BACKSPACE -> delete(-1);
            case GLFW.GLFW_KEY_DELETE -> delete(1);
            case GLFW.GLFW_KEY_HOME -> moveCursorToStart(shift);
            case GLFW.GLFW_KEY_END -> moveCursorToEnd(shift);
            case GLFW.GLFW_KEY_LEFT -> {
                if (isCtrlKeyDown()) {
                    moveCursorTo(getWordPosition(-1), shift);
                } else {
                    moveCursor(-1, shift);
                }
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (isCtrlKeyDown()) {
                    moveCursorTo(getWordPosition(1), shift);
                } else {
                    moveCursor(1, shift);
                }
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (validText) {
                    setFocused(false);
                    onEnterPressed();
                }
            }
            case GLFW.GLFW_KEY_TAB -> {
                if (validText) {
                    setFocused(false);
                    onTabPressed();
                }
            }
            default -> {
                // swallow other keys while focused so screen shortcuts don't fire
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, KeyModifiers modifiers) {
        if (!allowInput() || !isFocused()) {
            return false;
        }
        if (StringUtil.isAllowedChatCharacter(c)) {
            insertText(Character.toString(c));
        }
        return true;
    }

    public void onTextChanged() {
    }

    public void onTabPressed() {
    }

    public void onEnterPressed() {
    }

    /** The text as displayed (ghost text in italics when empty and unfocused). */
    public String getFormattedText() {
        return showGhost() ? ChatFormatting.ITALIC + ghostText : text;
    }

    private boolean showGhost() {
        return !isFocused() && text.isEmpty() && !ghostText.isEmpty();
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        drawTextBox(graphics, theme, x, y, w, h);
        Font font = theme.getFont();
        int textX = x + PAD;
        int textY = y + (h - 8) / 2;
        GuiHelper.pushScissor(getWindow(), x, y, w, h);
        if (showGhost()) {
            theme.drawString(graphics, getFormattedText(), textX, textY, theme.getContentColor(WidgetType.NORMAL).withAlpha(120), 0);
        } else {
            Color4I col = !validText ? Color4I.RED : textColor.isEmpty() ? theme.getContentColor(WidgetType.NORMAL) : textColor;
            String visible = font.plainSubstrByWidth(text.substring(Math.min(scroll, text.length())), w);
            theme.drawString(graphics, visible, textX, textY, col, 0);
            int cursorX = textX + font.width(text.substring(scroll, Math.max(scroll, cursor)));
            if (anchor != cursor) {
                int a = Mth.clamp(anchor, scroll, scroll + visible.length());
                int ax = textX + font.width(text.substring(scroll, a));
                int x0 = Math.min(ax, cursorX);
                int x1 = Math.min(Math.max(ax, cursorX), x + w);
                graphics.fill(RenderType.guiTextHighlight(), x0, textY - 1, x1, textY + theme.getFontHeight(), 0xFF0000FF);
            }
            if (isFocused() && System.currentTimeMillis() % 1000L > 500L) {
                if (cursor < text.length()) {
                    col.draw(graphics, cursorX, textY - 1, 1, theme.getFontHeight() + 1);
                } else {
                    col.draw(graphics, cursorX, textY + theme.getFontHeight() - 2, 5, 1);
                }
            }
        }
        GuiHelper.popScissor(getWindow());
        GuiHelper.setupDrawing();
    }

    public void drawTextBox(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawTextBox(graphics, x, y, w, h);
        if (label != null) {
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + 1, y - 5, 0F);
            pose.scale(0.5F, 0.5F, 1F);
            theme.drawString(graphics, label, 0, 0, labelColor, Theme.SHADOW);
            pose.popPose();
        }
    }

    public boolean isValid(String s) {
        return filter.test(s);
    }

    public final boolean isTextValid() {
        return validText;
    }

    @Override
    public CursorType getCursor() {
        return CursorType.IBEAM;
    }
}
