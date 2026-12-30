package wz.card.com;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * 横向自动换行的标签容器：标签一行排不下就折到下一行，
 * 避免状态/装备标签一个个竖排把对手区撑高、挤小中间战场牌。
 * 只承担标签流排布，不参与点击。
 */
public class TagFlowLayout extends ViewGroup {

    private final List<List<View>> rows = new ArrayList<List<View>>();
    private final List<Integer> rowHeights = new ArrayList<Integer>();
    private int gapX;
    private int gapY;
    /** 最多保留几行，超出的标签不再占高度（仍挂在对象上，不参与布局） */
    private int maxRows = Integer.MAX_VALUE;

    public TagFlowLayout(Context c) {
        super(c);
        gapX = dp(3);
        gapY = dp(2);
    }

    public void setMaxRows(int rows) { this.maxRows = rows; }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        rows.clear();
        rowHeights.clear();
        int padL = getPaddingLeft(), padT = getPaddingTop();
        int padR = getPaddingRight(), padB = getPaddingBottom();
        int mode = MeasureSpec.getMode(widthSpec);
        int size = MeasureSpec.getSize(widthSpec);
        int maxW = mode == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE : Math.max(0, size - padL - padR);

        List<View> row = new ArrayList<View>();
        int rowX = 0;
        int rowH = 0;
        int longestRowW = 0;

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightSpec);
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (row.size() > 0 && rowX + cw > maxW) {
                rows.add(row);
                rowHeights.add(rowH);
                longestRowW = Math.max(longestRowW, rowX - gapX);
                row = new ArrayList<View>();
                rowX = 0;
                rowH = 0;
            }
            row.add(child);
            rowX += cw + gapX;
            rowH = Math.max(rowH, ch);
        }
        if (row.size() > 0) {
            rows.add(row);
            rowHeights.add(rowH);
            longestRowW = Math.max(longestRowW, rowX - gapX);
        }

        int totalH = padT + padB;
        int rowsUsed = Math.min(rows.size(), maxRows);
        for (int r = 0; r < rowsUsed; r++) totalH += rowHeights.get(r) + (r > 0 ? gapY : 0);

        int totalW;
        if (mode == MeasureSpec.EXACTLY) {
            totalW = size;
        } else {
            totalW = Math.min(longestRowW + padL + padR,
                    mode == MeasureSpec.AT_MOST ? size : longestRowW + padL + padR);
        }
        setMeasuredDimension(resolveSize(totalW, widthSpec), resolveSize(totalH, heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int padL = getPaddingLeft(), padT = getPaddingTop();
        int y = padT;
        for (int ri = 0; ri < rows.size() && ri < maxRows; ri++) {
            List<View> row = rows.get(ri);
            int rowH = rowHeights.get(ri);
            int x = padL;
            for (View child : row) {
                int cw = child.getMeasuredWidth();
                int ch = child.getMeasuredHeight();
                child.layout(x, y, x + cw, y + ch);
                x += cw + gapX;
            }
            y += rowH + gapY;
        }
    }
}
