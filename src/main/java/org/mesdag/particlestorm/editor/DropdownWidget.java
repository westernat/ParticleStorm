package org.mesdag.particlestorm.editor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/// 编辑器的简单下拉列表组件：只管「列表」的渲染、滚动与命中检测，按钮本身由调用方绘制。
///
/// 调用方维护打开状态（[#toggle] / [#close]），每帧调用 [#render]；
/// 点击时用 [#hitTest] 取条目下标，滚轮用 [#contains] + [#scroll] 判断并滚动，
/// 截断文本的 tooltip 由调用方根据 [#hitTest] / [#item] / [#textWidth] 决定。
///
/// 粒子列表会额外开启搜索行与可拖动滚动条；其它下拉保持原来的行为。
final class DropdownWidget {
    /// 列表左右内边距（左侧 5、右侧 5）。
    private static final int PADDING = 10;

    private int x;
    private int listTop;
    private final int minWidth;
    private final int rowHeight;
    private int renderWidth;
    private List<String> items = List.of();
    private int selectedIndex = -1;
    private boolean open;
    private int visibleCapacity;
    private int renderedRows;
    private int scrollOffset;
    private boolean pendingScrollToSelected;

    private boolean searchable;
    private String search = "";
    private boolean searchFocused;
    private boolean draggingScrollbar;
    private double dragStartY;
    private int dragStartOffset;

    private int scrollbarX;
    private int scrollbarTop;
    private int scrollbarHeight;
    private int thumbHeight;

    public DropdownWidget(int x, int listTop, int minWidth, int rowHeight) {
        this.x = x;
        this.listTop = listTop;
        this.minWidth = minWidth;
        this.renderWidth = minWidth;
        this.rowHeight = rowHeight;
    }

    public void setItems(List<String> items) {
        if (!this.items.equals(items)) {
            this.items = items;
            this.scrollOffset = 0;
        }
    }

    /// 重新摆放列表（工具框宽度随窗口大小变化时用）。
    public void setPosition(int x, int listTop) {
        this.x = x;
        this.listTop = listTop;
    }

    public void setSelectedIndex(int selectedIndex) {
        this.selectedIndex = selectedIndex;
    }

    public void setSearchable(boolean searchable) {
        this.searchable = searchable;
    }

    public @Nullable String item(int index) {
        List<String> filtered = filteredItems();
        return index >= 0 && index < filtered.size() ? filtered.get(index) : null;
    }

    /// 当前列表实际宽度（按最长条目算出来的，渲染后才有意义）。
    public int textWidth() {
        return Math.max(1, this.renderWidth - PADDING);
    }

    public boolean isOpen() {
        return this.open;
    }

    public boolean isSearchFocused() {
        return this.open && this.searchable && this.searchFocused;
    }

    public void toggle() {
        if (this.open) {
            this.close();
            return;
        }
        this.openForUser();
    }

    private void openForUser() {
        this.open = true;
        this.scrollOffset = 0;
        this.pendingScrollToSelected = true;
        this.searchFocused = this.searchable;
        if (this.renderedRows == 0) {
            // 打开后、下一次 render 之前，hitTest 也要能命中（按全部条目算，render 时会再按可见高度截断）
            this.renderedRows = this.items.size();
        }
    }

    public void close() {
        this.open = false;
        this.searchFocused = false;
        this.draggingScrollbar = false;
        this.pendingScrollToSelected = false;
    }

    private List<String> filteredItems() {
        if (!this.searchable || this.search.isBlank()) {
            return this.items;
        }
        String query = this.search.toLowerCase();
        List<String> filtered = new ArrayList<>();
        for (String item : this.items) {
            if (item.toLowerCase().contains(query)) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    /// 在当前鼠标位置绘制列表；行数按 `maxBottom` 截断（超出屏幕的部分不画、也不可点），超出部分用滚动访问。
    public void render(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY, int maxBottom) {
        if (!this.open) {
            this.renderedRows = 0;
            return;
        }
        List<String> filtered = filteredItems();
        // 宽度 = 最长条目文本 + 内边距，至少 minWidth（按钮宽度）
        int longest = searchable ? font.width("Search: " + this.search) : 0;
        for (String item : filtered) {
            longest = Math.max(longest, font.width(item));
        }
        this.renderWidth = Math.max(this.minWidth, longest + PADDING);
        int contentTop = this.listTop + (this.searchable ? this.rowHeight : 0);
        this.visibleCapacity = Math.max(0, (maxBottom - contentTop) / this.rowHeight);
        if (this.pendingScrollToSelected && this.visibleCapacity > 0) {
            this.pendingScrollToSelected = false;
            this.scrollToSelected(filtered);
        }
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0, Math.max(0, filtered.size() - this.visibleCapacity));
        this.renderedRows = Math.min(filtered.size() - this.scrollOffset, this.visibleCapacity);
        int searchBottom = this.listTop + (this.searchable ? this.rowHeight : 0);
        if (this.searchable && this.renderedRows >= 0) {
            guiGraphics.fill(this.x, this.listTop, this.x + this.renderWidth, searchBottom, 0xF0181820);
            String text = this.search.isEmpty() ? "Search..." : "Search: " + this.search;
            int color = this.search.isEmpty() ? 0x777777 : 0xFFFFFF;
            guiGraphics.drawString(font, text, this.x + 5, this.listTop + 2, color, false);
            if (this.searchFocused) {
                int cursorX = this.x + 5 + font.width(this.search.isEmpty() ? "" : "Search: " + this.search);
                guiGraphics.fill(cursorX, this.listTop + 2, cursorX + 1, this.listTop + 10, 0xFFFFFFFF);
            }
        }
        if (this.renderedRows <= 0) {
            if (this.searchable) {
                guiGraphics.renderOutline(this.x, this.listTop, this.renderWidth,
                        (this.searchable ? this.rowHeight : 0), 0xFF4A4A58);
            }
            return;
        }
        int listBottom = contentTop + this.renderedRows * this.rowHeight;
        guiGraphics.fill(this.x, contentTop, this.x + this.renderWidth, listBottom, 0xF0181820);
        guiGraphics.renderOutline(this.x, this.listTop, this.renderWidth, listBottom - this.listTop, 0xFF4A4A58);
        for (int i = 0; i < this.renderedRows; i++) {
            int rowTop = contentTop + i * this.rowHeight;
            int itemIndex = this.scrollOffset + i;
            String item = filtered.get(itemIndex);
            boolean hover = mouseX >= this.x && mouseX < this.x + this.renderWidth && mouseY >= rowTop && mouseY < rowTop + this.rowHeight;
            boolean selected = this.items.indexOf(item) == this.selectedIndex;
            if (hover) {
                guiGraphics.fill(this.x + 1, rowTop, this.x + this.renderWidth - 1, rowTop + this.rowHeight, 0x40FFFFFF);
            } else if (selected) {
                guiGraphics.fill(this.x + 1, rowTop, this.x + this.renderWidth - 1, rowTop + this.rowHeight, 0x30226699);
            }
            String text = item;
            int textWidth = this.textWidth();
            if (font.width(text) > textWidth) {
                text = font.plainSubstrByWidth(text, textWidth - font.width("...")) + "...";
            }
            guiGraphics.drawString(font, text, this.x + 5, rowTop + 2, hover || selected ? 0xFFFFFF : 0xBBBBBB, false);
        }
        this.renderScrollbar(guiGraphics, contentTop, listBottom, filtered.size());
    }

    /// 首次按可见高度渲染时，把已选中条目滚动到可视区域中间。
    private void scrollToSelected(List<String> filtered) {
        if (this.selectedIndex < 0 || this.selectedIndex >= this.items.size()) {
            return;
        }
        int index = filtered.indexOf(this.items.get(this.selectedIndex));
        if (index < 0) {
            return;
        }
        int capacity = Math.max(1, this.visibleCapacity);
        int target = index - (capacity - 1) / 2;
        this.scrollOffset = Mth.clamp(target, 0, Math.max(0, filtered.size() - capacity));
    }

    /// 列表放不下时，右缘画一条滚动条（轨道 + 滑块）提示可滚动。
    private void renderScrollbar(GuiGraphics guiGraphics, int contentTop, int listBottom, int itemCount) {
        this.scrollbarX = this.x + this.renderWidth - 3;
        this.scrollbarTop = contentTop;
        this.scrollbarHeight = listBottom - contentTop;
        this.thumbHeight = 0;
        if (itemCount <= this.renderedRows) {
            return;
        }
        int trackHeight = this.scrollbarHeight;
        int thumb = Math.max(4, trackHeight * this.renderedRows / itemCount);
        int thumbY = contentTop + (trackHeight - thumb) * this.scrollOffset
                / Math.max(1, itemCount - this.renderedRows);
        this.thumbHeight = thumb;
        guiGraphics.fill(this.scrollbarX, contentTop, this.scrollbarX + 2, listBottom, 0x30101010);
        guiGraphics.fill(this.scrollbarX, thumbY, this.scrollbarX + 2, thumbY + thumb, 0x80CCCCCC);
    }

    /// 鼠标是否落在当前可见列表区域内（用于把滚轮交给下拉而不是场景缩放）。
    public boolean contains(double mouseX, double mouseY) {
        if (!this.open) return false;
        int contentTop = this.listTop + (this.searchable ? this.rowHeight : 0);
        return mouseX >= this.x && mouseX < this.x + this.renderWidth
                && mouseY >= this.listTop && mouseY < contentTop + this.renderedRows * this.rowHeight;
    }

    /// 按滚轮方向滚动一行。`scrollY > 0` 向上（看更靠前的条目）。
    public void scroll(double scrollY) {
        if (!this.open || scrollY == 0.0D) {
            return;
        }
        int maxOffset = Math.max(0, filteredItems().size() - this.visibleCapacity);
        this.scrollOffset = Mth.clamp(this.scrollOffset + (scrollY > 0.0D ? -1 : 1), 0, maxOffset);
    }

    /// 命中的条目下标（基于上次 [#render] 的可见行与滚动位置），未命中返回 -1。
    public int hitTest(double mouseX, double mouseY) {
        if (!this.open) return -1;
        int contentTop = this.listTop + (this.searchable ? this.rowHeight : 0);
        if (mouseX < this.x || mouseX >= this.x + this.renderWidth || mouseY < contentTop) {
            return -1;
        }
        int row = (int) ((mouseY - contentTop) / this.rowHeight);
        return row >= 0 && row < this.renderedRows ? this.scrollOffset + row : -1;
    }

    /// 搜索框 / 滚动条按下；返回 true 表示这次点击已被下拉消费。
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.open || button != 0) return false;
        if (this.searchable && mouseY >= this.listTop && mouseY < this.listTop + this.rowHeight) {
            this.searchFocused = true;
            return true;
        }
        if (this.thumbHeight > 0 && mouseX >= this.scrollbarX && mouseX < this.scrollbarX + 2
                && mouseY >= this.scrollbarTop && mouseY < this.scrollbarTop + this.scrollbarHeight) {
            this.draggingScrollbar = true;
            this.dragStartY = mouseY;
            this.dragStartOffset = this.scrollOffset;
            this.searchFocused = false;
            return true;
        }
        this.searchFocused = false;
        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY) {
        if (!this.open || !this.draggingScrollbar) return false;
        int contentTop = this.listTop + (this.searchable ? this.rowHeight : 0);
        int listBottom = contentTop + this.renderedRows * this.rowHeight;
        int trackHeight = listBottom - contentTop;
        int thumb = Math.max(4, trackHeight * this.renderedRows / Math.max(1, filteredItems().size()));
        int trackRange = Math.max(1, trackHeight - thumb);
        int maxOffset = Math.max(0, filteredItems().size() - this.visibleCapacity);
        int delta = (int) ((mouseY - this.dragStartY) * maxOffset / (double) trackRange);
        this.scrollOffset = Mth.clamp(this.dragStartOffset + delta, 0, maxOffset);
        return true;
    }

    public void mouseReleased() {
        this.draggingScrollbar = false;
    }

    public boolean charTyped(char codePoint, int modifiers) {
        if (!this.open || !this.searchable || !this.searchFocused) return false;
        if (codePoint >= 32 && codePoint != 127) {
            this.search += codePoint;
            this.scrollOffset = 0;
            return true;
        }
        return false;
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!this.open || !this.searchable || !this.searchFocused) return false;
        if (keyCode == 259) {
            if (!this.search.isEmpty()) {
                this.search = this.search.substring(0, this.search.length() - 1);
            }
            this.scrollOffset = 0;
            return true;
        }
        if (keyCode == 256) {
            this.close();
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            return true;
        }
        return false;
    }
}
