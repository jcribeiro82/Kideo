package com.liskovsoft.smartyoutubetv2.tv.presenter;

import androidx.leanback.widget.ListRowPresenter;
import androidx.leanback.widget.RowPresenter;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSectionIcons;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class CustomListRowPresenter extends ListRowPresenter {
    @androidx.annotation.Nullable
    private static android.widget.TextView findText(android.view.View view) {
        if (view instanceof android.widget.TextView) {
            return (android.widget.TextView) view;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.TextView found = findText(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public CustomListRowPresenter() {
        super(ViewUtil.FOCUS_ZOOM_FACTOR, ViewUtil.FOCUS_DIMMER_ENABLED);
        setSelectEffectEnabled(ViewUtil.ROW_SELECT_EFFECT_ENABLED);
    }

    @Override
    protected void onBindRowViewHolder(RowPresenter.ViewHolder holder, Object item) {
        super.onBindRowViewHolder(holder, item);
        if (KidsManager.isKidsUiEnabled() && holder.getHeaderViewHolder() != null) { // SmartTubeKids: Fredoka row titles
            android.view.View header = holder.getHeaderViewHolder().view;
            KidsFonts.apply(header);
            // Big drawn icon before the title (navigation without reading); a tap on the title says its name
            String title = item instanceof androidx.leanback.widget.Row && ((androidx.leanback.widget.Row) item).getHeaderItem() != null ?
                    ((androidx.leanback.widget.Row) item).getHeaderItem().getName() : null;
            android.widget.TextView label = findText(header);
            if (label != null && title != null) {
                android.content.Context context = label.getContext();
                int size = (int) (40 * context.getResources().getDisplayMetrics().density);
                label.setCompoundDrawablesWithIntrinsicBounds(
                        KidsSectionIcons.drawable(context, KidsSectionIcons.typeOf(context, title), size), null, null, null);
                label.setCompoundDrawablePadding((int) (10 * context.getResources().getDisplayMetrics().density));
                label.setGravity(android.view.Gravity.CENTER_VERTICAL);
                header.setOnClickListener(v -> KidsSectionIcons.onRowSelected(context, title, true));
            }
        }
    }
}
