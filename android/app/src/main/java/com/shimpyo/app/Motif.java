package com.shimpyo.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.List;

/**
 * 숨숨이 무늬: 둥근 바탕 위에 숨숨이에게서 가져온 작은 조각을 흩뿌린 그림판 (카드 배경용 Drawable).
 * 조각은 숨숨이 머리의 쉼표 잎 · PROUD 표정의 반짝 별 · 작은 점 · 숨 방울(빈 동그라미) 네 가지.
 * 모양은 Sumsumi의 시안 경로(COMMA · STAR)를 그대로 써서 캐릭터와 같은 그림체다.
 *
 * 규칙: 무늬는 숨숨이 곁에만 깐다 (오늘 카드 · 리포트 맨 위 · 온보딩 인사 · 개입 시트 머리).
 * 글자가 있는 쪽은 비우고 숨숨이 쪽으로 갈수록 진해지게(fade) 해서 숫자 · 문장을 가리지 않는다.
 * 자리는 seed로 정해져서 다시 그려도 무늬가 흔들리지 않는다.
 */
final class Motif extends Drawable {

    /** 무늬가 진해지는 쪽. 숨숨이가 있는 쪽을 고른다. AROUND는 가운데 숨숨이의 양옆 (가운데 자체와 먼 가장자리는 비움). */
    enum Side { RIGHT, LEFT, AROUND, ALL }

    private static final float CELL = 34f;   // dp, 조각 하나가 차지하는 칸
    private static final float LEAF_H = 15f; // dp, 쉼표 잎 높이
    private static final float STAR_R = 4.5f;
    private static final float DOT_R = 2f;
    private static final float RING_R = 3.5f;

    private final int maxAlpha, seed;
    private final float density, radiusPx;
    private final Side side;
    /** 위 모서리만 둥글게 (아래에서 올라오는 시트). */
    private boolean topCornersOnly;
    /** 무늬를 위에서 이 높이(px)까지만 깐다. 0이면 전체. 아래 30%는 흐려지며 사라진다. */
    private float bandPx;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private final List<Piece> pieces = new ArrayList<>();

    private static final class Piece {
        final Path path; // null이면 숨 방울(빈 동그라미)
        final float x, y, r;
        final int alpha;

        Piece(Path path, float x, float y, float r, int alpha) {
            this.path = path;
            this.x = x;
            this.y = y;
            this.r = r;
            this.alpha = alpha;
        }
    }

    /**
     * @param bg       바탕색 (카드 색)
     * @param ink      무늬 색 (바탕과 같은 계열의 진한 색, 진한 바탕이면 흰색)
     * @param maxAlpha 가장 진한 조각의 불투명도 (0~255). 글자를 가리지 않게 40 안팎
     * @param seed     무늬 자리 (카드마다 다르게)
     */
    Motif(Context c, int bg, float radiusDp, int ink, int maxAlpha, Side side, int seed) {
        this.maxAlpha = maxAlpha;
        this.side = side;
        this.seed = seed;
        this.density = c.getResources().getDisplayMetrics().density;
        this.radiusPx = radiusDp * density;
        bgPaint.setColor(bg);
        fill.setColor(ink);
        ring.setColor(ink);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.4f * density);
    }

    /** 위 모서리만 둥글게 (시트 바탕). */
    Motif topCornersOnly() {
        topCornersOnly = true;
        return this;
    }

    /** 무늬를 위쪽 bandDp까지만 (시트 머리줄 둘레). */
    Motif band(float bandDp) {
        bandPx = bandDp * density;
        return this;
    }

    @Override
    protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        box.set(b);
        clip.reset();
        float r = radiusPx, d = topCornersOnly ? 0 : radiusPx;
        clip.addRoundRect(box, new float[]{r, r, r, r, d, d, d, d}, Path.Direction.CW);
        layout(b.width(), b.height());
    }

    /** 칸마다 조각 하나를 seed로 정한 자리 · 모양 · 기울기로 놓는다. */
    private void layout(int w, int h) {
        pieces.clear();
        if (w <= 0 || h <= 0) return;
        float cell = CELL * density;
        int cols = (int) Math.ceil(w / cell) + 1, rows = (int) Math.ceil(h / cell) + 1;
        Path leaf = Sumsumi.path(Sumsumi.COMMA), star = Sumsumi.path(Sumsumi.STAR);
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                long k = hash(seed, r, col);
                float jx = (unit(k, 0) - 0.5f) * cell * 0.7f, jy = (unit(k, 1) - 0.5f) * cell * 0.7f;
                float x = (col + 0.5f + (r % 2) * 0.5f) * cell + jx, y = (r + 0.5f) * cell + jy;
                float f = fade(x / w);
                if (bandPx > 0) f *= smooth((bandPx - y) / (bandPx * 0.3f));
                if (f <= 0.02f) continue;
                int alpha = Math.round(maxAlpha * f * (0.55f + 0.45f * unit(k, 2)));
                float kind = unit(k, 3), rot = (unit(k, 4) - 0.5f) * 80f;
                Matrix m = new Matrix();
                if (kind < 0.42f) {          // 쉼표 잎: 시안 판에서 잎 가운데(100, 120)를 원점으로
                    float s = LEAF_H * density / 174f * (0.8f + 0.4f * unit(k, 5));
                    Path p = new Path(leaf);
                    m.setTranslate(-100, -120);
                    m.postScale(s, s);
                    m.postRotate(rot);
                    m.postTranslate(x, y);
                    p.transform(m);
                    pieces.add(new Piece(p, x, y, 0, alpha));
                } else if (kind < 0.62f) {   // 반짝 별
                    float s = STAR_R * density / 10f * (0.8f + 0.5f * unit(k, 5));
                    Path p = new Path(star);
                    m.setScale(s, s);
                    m.postTranslate(x, y);
                    p.transform(m);
                    pieces.add(new Piece(p, x, y, 0, alpha));
                } else if (kind < 0.82f) {   // 점
                    Path p = new Path();
                    p.addCircle(x, y, DOT_R * density, Path.Direction.CW);
                    pieces.add(new Piece(p, x, y, 0, alpha));
                } else if (kind < 0.94f) {   // 숨 방울
                    pieces.add(new Piece(null, x, y, RING_R * density * (0.8f + 0.5f * unit(k, 5)), alpha));
                }                            // 나머지는 빈칸 (빽빽하지 않게)
            }
        }
    }

    /** 가로 위치(0 왼쪽 ~ 1 오른쪽)에 따른 진하기. 글자 쪽 절반은 비운다. */
    private float fade(float t) {
        switch (side) {
            case RIGHT: return smooth((t - 0.52f) / 0.4f);
            case LEFT: return smooth((0.48f - t) / 0.4f);
            case AROUND: {
                float d = Math.abs(t - 0.5f); // 가운데(숨숨이) 바로 뒤와 먼 가장자리는 비운다
                return smooth((d - 0.1f) / 0.08f) * smooth((0.4f - d) / 0.12f);
            }
            default: return 1f;
        }
    }

    private static float smooth(float v) {
        v = Math.max(0f, Math.min(1f, v));
        return v * v * (3 - 2 * v);
    }

    private static long hash(int seed, int r, int c) {
        long h = seed * 0x9E3779B97F4A7C15L + r * 0xC2B2AE3D27D4EB4FL + c * 0x165667B19E3779F9L;
        h ^= (h >>> 31);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 29);
        return h;
    }

    /** hash에서 꺼낸 i번째 0~1 값. */
    private static float unit(long h, int i) {
        long v = h * (0x9E3779B97F4A7C15L + i * 0x632BE59BD9B4E019L);
        v ^= (v >>> 33);
        return ((v >>> 40) & 0xFFFFFF) / (float) 0x1000000;
    }

    @Override
    public void draw(Canvas c) {
        c.drawPath(clip, bgPaint);
        c.save();
        c.clipPath(clip);
        for (Piece p : pieces) {
            if (p.path == null) {
                ring.setAlpha(p.alpha);
                c.drawCircle(p.x, p.y, p.r, ring);
            } else {
                fill.setAlpha(p.alpha);
                c.drawPath(p.path, fill);
            }
        }
        c.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        bgPaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        bgPaint.setColorFilter(cf);
        fill.setColorFilter(cf);
        ring.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public void getOutline(android.graphics.Outline outline) {
        if (android.os.Build.VERSION.SDK_INT >= 30) outline.setPath(clip);
        else outline.setRoundRect(getBounds(), radiusPx); // 그림자를 쓰지 않으니 근사로 충분
    }
}
