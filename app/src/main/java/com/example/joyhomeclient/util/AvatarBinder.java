package com.example.joyhomeclient.util;

import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.joyhomeclient.data.ServerConfig;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;

/**
 * 头像展示：有服务端头像地址时加载图片（圆形裁剪）；列表页可用姓名首字作为回退。
 */
public final class AvatarBinder {

    private AvatarBinder() {
    }

    public static void bind(@NonNull final TextView letterView, @NonNull final ImageView imageView,
                            @Nullable String name, @Nullable String avatarUrl) {
        bind(letterView, imageView, name, avatarUrl, true);
    }

    /** 绑定头像；showInitialFallback=false 时可隐藏无头像时的姓名首字回退。 */
    public static void bind(@NonNull final TextView letterView, @NonNull final ImageView imageView,
                            @Nullable String name, @Nullable String avatarUrl,
                            boolean showInitialFallback) {
        String trimmedName = name == null ? "" : name.trim();
        letterView.setText(trimmedName.isEmpty() ? "" : trimmedName.substring(0, 1));
        letterView.setVisibility(showInitialFallback ? View.VISIBLE : View.GONE);

        if (TextUtils.isEmpty(avatarUrl)) {
            Glide.with(imageView).clear(imageView);
            imageView.setVisibility(View.GONE);
            return;
        }
        // 重新绑定前先清掉旧请求和旧图，避免资料保存后仍显示上一张头像。
        Glide.with(imageView).clear(imageView);
        String imageUrl = resolveAvatarUrl(imageView, avatarUrl.trim());
        // 先显示 ImageView，避免图片异步加载期间一直保持 XML 的 gone 状态。
        imageView.setVisibility(View.VISIBLE);
        Glide.with(imageView)
                .load(Uri.parse(imageUrl))
                .circleCrop()
                // 头像可能在服务端被替换，进入资料页时必须读取最新文件。
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .skipMemoryCache(true)
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                                Target<Drawable> target, boolean isFirstResource) {
                        Log.e("AvatarBinder", "头像加载失败: " + imageUrl, e);
                        imageView.setVisibility(View.GONE);
                        letterView.setVisibility(showInitialFallback ? View.VISIBLE : View.GONE);
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Drawable resource, Object model,
                                                   Target<Drawable> target, DataSource dataSource,
                                                   boolean isFirstResource) {
                        imageView.setVisibility(View.VISIBLE);
                        letterView.setVisibility(View.GONE);
                        return false;
                    }
                })
                .into(imageView);
    }

    private static String resolveAvatarUrl(@NonNull ImageView imageView, @NonNull String value) {
        okhttp3.HttpUrl base = okhttp3.HttpUrl.parse(
                ServerConfig.getBaseUrl(imageView.getContext()));

        // 数据库可能保存的是旧服务器生成的完整地址。头像属于当前服务端资源，
        // 保留接口路径但替换成客户端当前配置的服务器，避免旧 IP 无法访问。
        int avatarPathStart = value.indexOf("/api/users/avatar/");
        if (avatarPathStart >= 0 && base != null) {
            return base.resolve(value.substring(avatarPathStart + 1)).toString();
        }
        if (value.startsWith("http://") || value.startsWith("https://")) {
            return value;
        }
        // 兼容数据库里保存的文件名或 uploads/avatars/相对路径。
        String filename = value.substring(value.lastIndexOf('/') + 1);
        if (filename.matches("[A-Za-z0-9-]+\\.(jpg|jpeg|png|webp|gif)")) {
            value = "api/users/avatar/" + filename;
        }
        if (base == null) {
            return value;
        }
        return base.resolve(value).toString();
    }
}
