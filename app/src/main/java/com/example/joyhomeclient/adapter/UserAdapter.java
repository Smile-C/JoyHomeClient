package com.example.joyhomeclient.adapter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.joyhomeclient.R;
import com.example.joyhomeclient.model.User;
import com.example.joyhomeclient.util.AvatarBinder;
import com.example.joyhomeclient.util.BirthTimeFormat;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public class UserAdapter extends ListAdapter<User, UserAdapter.UserViewHolder> {

    public interface OnUserClickListener {
        void onUserClick(@NonNull User user);
    }

    private static final DiffUtil.ItemCallback<User> DIFF_CALLBACK = new DiffUtil.ItemCallback<User>() {
        @Override
        public boolean areItemsTheSame(@NonNull User oldItem, @NonNull User newItem) {
            return oldItem.getId() == newItem.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull User oldItem, @NonNull User newItem) {
            return oldItem.getGender() == newItem.getGender()
                    && Objects.equals(oldItem.getName(), newItem.getName())
                    && Objects.equals(oldItem.getPhone(), newItem.getPhone())
                    && Objects.equals(oldItem.getAvatar(), newItem.getAvatar())
                    && Objects.equals(oldItem.getRelation(), newItem.getRelation())
                    && Objects.equals(oldItem.getRemark(), newItem.getRemark())
                    && Objects.equals(oldItem.getBirthTime(), newItem.getBirthTime());
        }
    };

    private Set<Long> onlineUserIds = Collections.emptySet();
    private OnUserClickListener onUserClickListener;

    public UserAdapter() {
        super(DIFF_CALLBACK);
    }

    public void setOnUserClickListener(@Nullable OnUserClickListener listener) {
        onUserClickListener = listener;
    }

    /** 刷新在线成员集合，已显示的列表项会重新绑定在线状态。 */
    public void setOnlineUserIds(Collection<Long> ids) {
        Set<Long> updated = ids == null || ids.isEmpty()
                ? Collections.emptySet()
                : Collections.unmodifiableSet(new HashSet<>(ids));
        if (updated.equals(onlineUserIds)) {
            return;
        }
        onlineUserIds = updated;
        if (getItemCount() > 0) {
            notifyItemRangeChanged(0, getItemCount());
        }
    }

    @NonNull
    @Override
    public UserViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View itemView = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_user, parent, false);
        return new UserViewHolder(itemView);
    }

    @Override
    public void onBindViewHolder(@NonNull UserViewHolder holder, int position) {
        holder.bind(getItem(position), onlineUserIds, onUserClickListener);
    }

    static class UserViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvAvatar;
        private final ImageView ivAvatar;
        private final TextView tvName;
        private final TextView tvRelation;
        private final TextView tvGender;
        private final TextView tvPhone;
        private final TextView tvBirth;
        private final TextView tvRemark;
        private final View presenceDot;
        private final TextView tvPresence;

        UserViewHolder(@NonNull View itemView) {
            super(itemView);
            tvAvatar = itemView.findViewById(R.id.tv_avatar);
            ivAvatar = itemView.findViewById(R.id.iv_avatar);
            tvName = itemView.findViewById(R.id.tv_name);
            tvRelation = itemView.findViewById(R.id.tv_relation);
            tvGender = itemView.findViewById(R.id.tv_gender);
            tvPhone = itemView.findViewById(R.id.tv_phone);
            tvBirth = itemView.findViewById(R.id.tv_birth);
            tvRemark = itemView.findViewById(R.id.tv_remark);
            presenceDot = itemView.findViewById(R.id.view_presence_dot);
            tvPresence = itemView.findViewById(R.id.tv_presence);
        }

        void bind(User user, Set<Long> onlineUserIds,
                  @Nullable OnUserClickListener onUserClickListener) {
            Context context = itemView.getContext();

            itemView.setOnClickListener(onUserClickListener == null
                    ? null : view -> onUserClickListener.onUserClick(user));

            String name = TextUtils.isEmpty(user.getName())
                    ? context.getString(R.string.user_unnamed)
                    : user.getName();
            tvName.setText(name);
            AvatarBinder.bind(tvAvatar, ivAvatar, name, user.getAvatar());

            tvRelation.setText(TextUtils.isEmpty(user.getRelation())
                    ? context.getString(R.string.user_default_relation)
                    : user.getRelation());

            int genderTextRes;
            int genderColorRes;
            if (user.getGender() == 1) {
                genderTextRes = R.string.gender_male;
                genderColorRes = R.color.avatar_blue;
            } else if (user.getGender() == 2) {
                genderTextRes = R.string.gender_female;
                genderColorRes = R.color.avatar_pink;
            } else {
                genderTextRes = R.string.gender_unknown;
                genderColorRes = R.color.avatar_default;
            }
            tvGender.setText(genderTextRes);
            ColorStateList genderColor = ColorStateList.valueOf(context.getColor(genderColorRes));
            tvGender.setBackgroundTintList(genderColor);
            tvAvatar.setBackgroundTintList(genderColor);
            ivAvatar.setBackgroundTintList(genderColor);

            tvPhone.setText(TextUtils.isEmpty(user.getPhone())
                    ? context.getString(R.string.phone_missing)
                    : user.getPhone());

            boolean online = onlineUserIds.contains(user.getId());
            int presenceColor = context.getColor(
                    online ? R.color.presence_online : R.color.presence_offline);
            tvPresence.setText(online ? R.string.presence_online : R.string.presence_offline);
            tvPresence.setTextColor(presenceColor);
            presenceDot.setBackgroundTintList(ColorStateList.valueOf(presenceColor));

            if (TextUtils.isEmpty(user.getBirthTime())) {
                tvBirth.setText(R.string.birth_unknown);
            } else {
                tvBirth.setText(context.getString(
                        R.string.birth_prefix,
                        BirthTimeFormat.formatDisplay(user.getBirthTime())));
            }

            if (TextUtils.isEmpty(user.getRemark())) {
                tvRemark.setVisibility(View.GONE);
            } else {
                tvRemark.setVisibility(View.VISIBLE);
                tvRemark.setText(context.getString(R.string.remark_prefix, user.getRemark()));
            }
        }
    }
}
