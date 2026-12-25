package com.example.joyhomeclient;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.IntentCompat;

import com.example.joyhomeclient.model.User;
import com.example.joyhomeclient.util.AvatarBinder;
import com.example.joyhomeclient.util.BirthTimeFormat;

/** 家庭页成员详情。资料来自家庭成员列表接口，点击列表项即可打开。 */
public class MemberDetailActivity extends BaseActivity {

    public static final String EXTRA_USER = "member_user";
    public static final String EXTRA_ONLINE = "member_online";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_member_detail);

        User user = IntentCompat.getSerializableExtra(getIntent(), EXTRA_USER, User.class);
        if (user == null) {
            finish();
            return;
        }

        View content = findViewById(R.id.member_detail_content);
        applyInsets(content);
        findViewById(R.id.btn_member_detail_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_member_chat).setOnClickListener(v -> showComingSoon());
        findViewById(R.id.btn_member_voice).setOnClickListener(v -> showComingSoon());
        findViewById(R.id.btn_member_video).setOnClickListener(v -> showComingSoon());
        bindUser(user, getIntent().getBooleanExtra(EXTRA_ONLINE, false));
    }

    private void showComingSoon() {
        Toast.makeText(this, R.string.member_contact_coming_soon, Toast.LENGTH_SHORT).show();
    }

    private void bindUser(User user, boolean online) {
        String name = TextUtils.isEmpty(user.getName())
                ? getString(R.string.user_unnamed) : user.getName();
        AvatarBinder.bind(findViewById(R.id.tv_member_avatar),
                (ImageView) findViewById(R.id.iv_member_avatar), name, user.getAvatar());
        ((TextView) findViewById(R.id.tv_member_name)).setText(name);
        ((TextView) findViewById(R.id.tv_member_relation)).setText(
                TextUtils.isEmpty(user.getRelation())
                        ? getString(R.string.user_default_relation) : user.getRelation());

        int presenceColor = getColor(online ? R.color.presence_online : R.color.presence_offline);
        View presenceDot = findViewById(R.id.view_member_presence_dot);
        presenceDot.setBackgroundTintList(ColorStateList.valueOf(presenceColor));
        TextView presenceText = findViewById(R.id.tv_member_presence);
        presenceText.setText(online ? R.string.presence_online : R.string.presence_offline);
        presenceText.setTextColor(presenceColor);

        setDetailRow(R.id.row_member_phone, R.string.profile_label_phone,
                TextUtils.isEmpty(user.getPhone())
                        ? getString(R.string.phone_missing) : user.getPhone());
        setDetailRow(R.id.row_member_gender, R.string.profile_label_gender,
                genderText(user.getGender()));
        setDetailRow(R.id.row_member_birth, R.string.profile_label_birth,
                TextUtils.isEmpty(user.getBirthTime())
                        ? getString(R.string.birth_unknown)
                        : BirthTimeFormat.formatDisplay(user.getBirthTime()));
        setDetailRow(R.id.row_member_remark, R.string.profile_label_remark,
                TextUtils.isEmpty(user.getRemark())
                        ? getString(R.string.profile_value_empty) : user.getRemark());
    }

    private void setDetailRow(int rowId, int labelRes, String value) {
        View row = findViewById(rowId);
        ((TextView) row.findViewById(R.id.tv_detail_label)).setText(labelRes);
        ((TextView) row.findViewById(R.id.tv_detail_value)).setText(value);
    }

    private String genderText(int gender) {
        if (gender == 1) return getString(R.string.gender_male);
        if (gender == 2) return getString(R.string.gender_female);
        return getString(R.string.gender_unknown);
    }
}
