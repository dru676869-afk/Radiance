package org.levimc.launcher.ui.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import org.levimc.launcher.core.versions.GameVersion;
import org.levimc.launcher.util.LauncherStorage;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lightweight, touch-rotatable block-model preview for the active Bedrock instance.
 * Uses the local custom skin texture when Minecraft has exposed one in its instance data.
 */
public class Skin3DView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix textureMatrix = new Matrix();
    private Bitmap skin;
    private float rotation = -24f;
    private float downX;
    private float lastX;
    private boolean dragging;
    private boolean hasLocalSkin;

    public Skin3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        fallbackPaint.setColor(Color.rgb(125, 132, 143));
        setContentDescription("Rotatable 3D preview of the active Minecraft skin");
    }

    public void setActiveInstance(GameVersion version) {
        Bitmap loaded = loadActiveSkin(getContext(), version);
        if (skin != null && skin != loaded) skin.recycle();
        skin = loaded;
        hasLocalSkin = loaded != null;
        invalidate();
    }

    public boolean hasLocalSkinTexture() {
        return hasLocalSkin;
    }

    private static Bitmap loadActiveSkin(Context context, GameVersion version) {
        if (version == null) return null;
        String profile = version.getStorageProfileId();
        File[] roots = new File[4];
        try {
            roots[0] = LauncherStorage.getStorageGameDataDir(context, profile, version.versionIsolation, false);
            roots[1] = LauncherStorage.getStorageGameDataDir(context, profile, version.versionIsolation, true);
            roots[2] = LauncherStorage.getSharedGameDataDir(context, false);
            roots[3] = LauncherStorage.getSharedGameDataDir(context, true);
        } catch (Exception ignored) {
            return null;
        }
        String[] names = {"minecraftpe/custom.png", "minecraftpe/customslim.png",
                "minecraftpe/skin.png", "custom.png"};
        for (File root : roots) {
            if (root == null) continue;
            for (String name : names) {
                File file = new File(root, name);
                if (!file.isFile()) continue;
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
                if (bitmap != null && bitmap.getWidth() >= 64 && bitmap.getHeight() >= 32) return bitmap;
                if (bitmap != null) bitmap.recycle();
            }
        }
        return null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float centerX = getWidth() * 0.5f;
        float centerY = getHeight() * 0.54f;
        float scale = Math.min(getWidth() / 150f, getHeight() / 170f);
        canvas.save();
        canvas.translate(centerX, centerY);
        canvas.scale(scale, scale);
        List<Face> faces = new ArrayList<>();
        // Minecraft player proportions: 8x8x8 head, 8x12x4 torso, 4x12x4 limbs.
        addBox(faces, -4, 8, -2, 8, 12, 4, new int[][]{
                {20,20,8,12},{32,20,8,12},{16,20,4,12},{28,20,4,12},{20,16,8,4},{28,16,8,4}});
        addBox(faces, -4, 20, -4, 8, 8, 8, new int[][]{
                {8,8,8,8},{24,8,8,8},{0,8,8,8},{16,8,8,8},{8,0,8,8},{16,0,8,8}});
        addBox(faces, -8, 8, -2, 4, 12, 4, new int[][]{
                {44,20,4,12},{52,20,4,12},{40,20,4,12},{48,20,4,12},{44,16,4,4},{48,16,4,4}});
        addBox(faces, 4, 8, -2, 4, 12, 4, new int[][]{
                {36,52,4,12},{52,52,4,12},{32,52,4,12},{40,52,4,12},{36,48,4,4},{40,48,4,4}});
        addBox(faces, -4, -4, -2, 4, 12, 4, new int[][]{
                {4,20,4,12},{12,20,4,12},{0,20,4,12},{8,20,4,12},{4,16,4,4},{8,16,4,4}});
        addBox(faces, 0, -4, -2, 4, 12, 4, new int[][]{
                {20,52,4,12},{28,52,4,12},{16,52,4,12},{24,52,4,12},{20,48,4,4},{24,48,4,4}});
        faces.sort(Comparator.comparingDouble(f -> f.depth));
        for (Face face : faces) drawFace(canvas, face);
        canvas.restore();

        if (!hasLocalSkin) {
            paint.setColor(Color.argb(190, 230, 230, 230));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(10f * getResources().getDisplayMetrics().density);
            canvas.drawText("Local skin texture not found", centerX, getHeight() - 8f * getResources().getDisplayMetrics().density, paint);
        }
    }

    private void addBox(List<Face> out, float x, float y, float z, float w, float h, float d, int[][] uv) {
        float[][] p = {
                {x,y,z}, {x+w,y,z}, {x+w,y+h,z}, {x,y+h,z},
                {x,y,z+d}, {x+w,y,z+d}, {x+w,y+h,z+d}, {x,y+h,z+d}
        };
        int[][] indices = {
                {3,2,1,0}, {4,5,6,7}, {0,3,7,4},
                {1,5,6,2}, {3,7,6,2}, {0,1,5,4}
        };
        for (int f=0; f<6; f++) {
            float[][] points = new float[4][3];
            float depth = 0;
            for (int i=0;i<4;i++) {
                points[i] = p[indices[f][i]];
                depth += rotate(points[i])[2];
            }
            out.add(new Face(points, uv[f], depth / 4f));
        }
    }

    private float[] rotate(float[] p) {
        double a = Math.toRadians(rotation);
        float rx = (float)(p[0] * Math.cos(a) - p[2] * Math.sin(a));
        float rz = (float)(p[0] * Math.sin(a) + p[2] * Math.cos(a));
        // Isometric-like projection with a slight view from above.
        float py = p[1] * 0.88f - rz * 0.48f;
        float px = rx + rz * 0.34f;
        return new float[]{px, -py, rz};
    }

    private void drawFace(Canvas canvas, Face face) {
        float[][] projected = new float[4][2];
        for (int i=0;i<4;i++) {
            float[] p = rotate(face.points[i]);
            projected[i][0] = p[0] * 3.6f;
            projected[i][1] = p[1] * 3.6f;
        }
        Path path = new Path();
        path.moveTo(projected[0][0], projected[0][1]);
        for (int i=1;i<4;i++) path.lineTo(projected[i][0], projected[i][1]);
        path.close();
        if (skin == null || skin.getWidth() < 64 || skin.getHeight() < 32) {
            int shade = face.depth > 1 ? 155 : face.depth < -1 ? 205 : 180;
            fallbackPaint.setColor(Color.rgb(shade, shade, shade));
            canvas.drawPath(path, fallbackPaint);
            return;
        }
        int sx=face.uv[0], sy=face.uv[1], sw=face.uv[2], sh=face.uv[3];
        if (sx + sw > skin.getWidth() || sy + sh > skin.getHeight()) return;
        float[] src = {sx,sy, sx+sw,sy, sx+sw,sy+sh, sx,sy+sh};
        float[] dst = {projected[0][0],projected[0][1], projected[1][0],projected[1][1],
                projected[2][0],projected[2][1], projected[3][0],projected[3][1]};
        textureMatrix.setPolyToPoly(src, 0, dst, 0, 4);
        int save = canvas.save();
        canvas.clipPath(path);
        canvas.drawBitmap(skin, textureMatrix, paint);
        canvas.restoreToCount(save);
        paint.setColor(Color.argb(45,0,0,0));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.35f);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = event.getX();
                dragging = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    float dx = event.getX() - lastX;
                    rotation += dx * 0.8f;
                    lastX = event.getX();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                performClick();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private static final class Face {
        final float[][] points;
        final int[] uv;
        final float depth;
        Face(float[][] points, int[] uv, float depth) {
            this.points = points;
            this.uv = uv;
            this.depth = depth;
        }
    }
}
