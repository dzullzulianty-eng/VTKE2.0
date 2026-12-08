/*
 * Copyright 2013 Dolphin Emulator Project
 * SPDX-License-Identifier: GPL-2.0-or-later
 */

package org.vita3k.emulator.overlay;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.view.MotionEvent;

/**
 * Interactive Vita button model. The Attack on Titan variant uses a Canvas
 * skin for the on-screen controls so the touch bounds and the visible artwork
 * are always the same object (there is no second overlay view to overlap it).
 */
public final class InputOverlayDrawableButton
{
  private int mLegacyId;
  private int mControl;
  private int mTrackId;
  private int mPreviousTouchX, mPreviousTouchY;
  private int mControlPositionX, mControlPositionY;
  private int mWidth;
  private int mHeight;
  private BitmapDrawable mDefaultStateBitmap;
  private BitmapDrawable mPressedStateBitmap;
  private boolean mPressedState = false;
  private int mRole = 0;

  private final boolean mCanvasStyle;
  private final boolean mCanvasShoulder;
  private final String mCanvasPrimaryLabel;
  private final String mCanvasCaption;
  private final Rect mCanvasBounds = new Rect();
  private int mCanvasAlpha = 255;

  private final Paint mCanvasShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mCanvasFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mCanvasStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mCanvasInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mCanvasTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mCanvasIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

  /** Legacy bitmap-backed constructor retained for the standard overlay path. */
  public InputOverlayDrawableButton(Resources res, Bitmap defaultStateBitmap,
          Bitmap pressedStateBitmap, int legacyId, int control, int role)
  {
    mTrackId = -1;
    mDefaultStateBitmap = new BitmapDrawable(res, defaultStateBitmap);
    mPressedStateBitmap = new BitmapDrawable(res, pressedStateBitmap);
    mLegacyId = legacyId;
    mControl = control;
    mWidth = mDefaultStateBitmap.getIntrinsicWidth();
    mHeight = mDefaultStateBitmap.getIntrinsicHeight();
    mRole = role;
    mCanvasStyle = false;
    mCanvasShoulder = false;
    mCanvasPrimaryLabel = "";
    mCanvasCaption = "";
  }

  /** Canvas-backed constructor used by the single-game Attack on Titan HUD. */
  public InputOverlayDrawableButton(int width, int height, int legacyId, int control,
          int role, String primaryLabel, String caption, boolean shoulder)
  {
    mTrackId = -1;
    mDefaultStateBitmap = null;
    mPressedStateBitmap = null;
    mLegacyId = legacyId;
    mControl = control;
    mWidth = Math.max(1, width);
    mHeight = Math.max(1, height);
    mRole = role;
    mCanvasStyle = true;
    mCanvasShoulder = shoulder;
    mCanvasPrimaryLabel = primaryLabel != null ? primaryLabel : "";
    mCanvasCaption = caption != null ? caption : "";
    mCanvasTextPaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    mCanvasTextPaint.setTextAlign(Paint.Align.CENTER);
  }

  public int getLegacyId() { return mLegacyId; }
  public int getControl() { return mControl; }
  public void setTrackId(int trackId) { mTrackId = trackId; }
  public int getTrackId() { return mTrackId; }
  public int getRole() { return mRole; }
  public boolean getPressed() { return mPressedState; }

  public void onConfigureTouch(MotionEvent event)
  {
    switch (event.getAction())
    {
      case MotionEvent.ACTION_DOWN:
        mPreviousTouchX = (int) event.getX();
        mPreviousTouchY = (int) event.getY();
        break;
      case MotionEvent.ACTION_MOVE:
        mControlPositionX += (int) event.getX() - mPreviousTouchX;
        mControlPositionY += (int) event.getY() - mPreviousTouchY;
        setBounds(mControlPositionX, mControlPositionY, getWidth() + mControlPositionX,
                getHeight() + mControlPositionY);
        mPreviousTouchX = (int) event.getX();
        mPreviousTouchY = (int) event.getY();
        break;
    }
  }

  public void setPosition(int x, int y)
  {
    mControlPositionX = x;
    mControlPositionY = y;
  }

  public void draw(Canvas canvas)
  {
    if (mCanvasStyle)
    {
      drawCanvasButton(canvas);
      return;
    }
    getCurrentStateBitmapDrawable().draw(canvas);
  }

  private void drawCanvasButton(Canvas canvas)
  {
    if (mCanvasBounds.isEmpty()) return;
    float width = mWidth, height = mHeight;
    float inset = Math.max(2.0f, Math.min(width, height) * 0.035f);
    float cx = width * 0.5f, cy = height * 0.5f;
    canvas.save();
    canvas.translate(mCanvasBounds.left, mCanvasBounds.top);
    canvas.scale(mCanvasBounds.width() / width, mCanvasBounds.height() / height);
    setPaintColor(mCanvasShadowPaint, 0xD9000000);
    setPaintColor(mCanvasFillPaint, mPressedState ? 0xF45B291E : 0xEF101820);
    setPaintColor(mCanvasStrokePaint, mPressedState ? 0xFFFFD18A : 0xFFD2A45D);
    setPaintColor(mCanvasInnerPaint, mPressedState ? 0xFFFFB45D : 0x778FA5B7);

    if (mCanvasShoulder)
    {
      RectF panel = new RectF(inset, inset, width - inset, height - inset);
      float corner = height * 0.22f;
      canvas.drawRoundRect(new RectF(inset, inset + height * 0.055f,
              width - inset, height - inset + height * 0.055f), corner, corner, mCanvasShadowPaint);
      canvas.drawRoundRect(panel, corner, corner, mCanvasFillPaint);
      mCanvasStrokePaint.setStyle(Paint.Style.STROKE);
      mCanvasStrokePaint.setStrokeWidth(Math.max(2.0f, height * 0.025f));
      canvas.drawRoundRect(panel, corner, corner, mCanvasStrokePaint);
      mCanvasInnerPaint.setStyle(Paint.Style.STROKE);
      mCanvasInnerPaint.setStrokeWidth(Math.max(1.0f, height * 0.012f));
      canvas.drawRoundRect(new RectF(inset * 2, inset * 2, width - inset * 2, height - inset * 2),
              corner * 0.72f, corner * 0.72f, mCanvasInnerPaint);
      mCanvasTextPaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
      mCanvasTextPaint.setTextAlign(Paint.Align.CENTER);
      mCanvasTextPaint.setColor(Color.WHITE);
      mCanvasTextPaint.setAlpha(mCanvasAlpha);
      mCanvasTextPaint.setTextSize(height * 0.40f);
      canvas.drawText(mCanvasPrimaryLabel, width * 0.25f, height * 0.56f, mCanvasTextPaint);
      drawAotIcon(canvas, width * 0.72f, height * 0.39f, height * 0.34f);
      mCanvasTextPaint.setColor(0xFFFFC77B);
      mCanvasTextPaint.setTextSize(height * 0.135f);
      canvas.drawText(mCanvasCaption, width * 0.5f, height * 0.86f, mCanvasTextPaint);
      mCanvasInnerPaint.setStyle(Paint.Style.FILL);
      mCanvasInnerPaint.setColor(0xFFE14C3E);
      mCanvasInnerPaint.setAlpha(mCanvasAlpha);
      canvas.drawCircle(width * 0.09f, height * 0.22f, Math.max(1.5f, height * 0.045f), mCanvasInnerPaint);
      canvas.drawCircle(width * 0.91f, height * 0.22f, Math.max(1.5f, height * 0.045f), mCanvasInnerPaint);
    }
    else
    {
      float radius = Math.min(width, height) * 0.455f;
      canvas.drawCircle(cx, cy + inset * 0.62f, radius + inset * 0.45f, mCanvasShadowPaint);
      mCanvasFillPaint.setStyle(Paint.Style.FILL);
      canvas.drawCircle(cx, cy, radius, mCanvasStrokePaint);
      canvas.drawCircle(cx, cy, radius - inset * 1.3f, mCanvasFillPaint);
      mCanvasInnerPaint.setStyle(Paint.Style.STROKE);
      mCanvasInnerPaint.setStrokeWidth(Math.max(1.5f, radius * 0.035f));
      canvas.drawCircle(cx, cy, radius * 0.82f, mCanvasInnerPaint);
      mCanvasInnerPaint.setStyle(Paint.Style.FILL);
      mCanvasInnerPaint.setColor(0xFFD94A3C);
      mCanvasInnerPaint.setAlpha(mCanvasAlpha);
      canvas.drawCircle(cx, cy - radius * 0.83f, Math.max(1.4f, radius * 0.055f), mCanvasInnerPaint);
      mCanvasInnerPaint.setColor(0xFFDFC08A);
      canvas.drawCircle(cx - radius * 0.67f, cy + radius * 0.48f, Math.max(1.0f, radius * 0.035f), mCanvasInnerPaint);
      canvas.drawCircle(cx + radius * 0.67f, cy + radius * 0.48f, Math.max(1.0f, radius * 0.035f), mCanvasInnerPaint);
      drawAotIcon(canvas, cx, cy - height * 0.095f, Math.min(width, height) * 0.34f);
      mCanvasTextPaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
      mCanvasTextPaint.setTextAlign(Paint.Align.CENTER);
      mCanvasTextPaint.setColor(0xFFFFD18A);
      mCanvasTextPaint.setAlpha(mCanvasAlpha);
      mCanvasTextPaint.setTextSize(height * 0.125f);
      canvas.drawText(mCanvasCaption, cx, height * 0.825f, mCanvasTextPaint);
    }
    canvas.restore();
  }

  private void drawAotIcon(Canvas canvas, float centerX, float centerY, float size)
  {
    canvas.save();
    canvas.translate(centerX, centerY);
    canvas.scale(size / 48.0f, size / 48.0f);
    mCanvasIconPaint.setStyle(Paint.Style.STROKE);
    mCanvasIconPaint.setStrokeCap(Paint.Cap.ROUND);
    mCanvasIconPaint.setStrokeJoin(Paint.Join.ROUND);
    mCanvasIconPaint.setStrokeWidth(2.8f);
    mCanvasIconPaint.setColor(mPressedState ? 0xFFFFE9C8 : 0xFFF2D6A2);
    mCanvasIconPaint.setAlpha(mCanvasAlpha);
    Path p = new Path();
    String kind = mCanvasCaption == null ? "" : mCanvasCaption.toUpperCase(java.util.Locale.ROOT);
    if ("ATTACK".equals(kind) || "SWING".equals(kind))
    {
      p.moveTo(-17,15); p.lineTo(12,-14); p.lineTo(21,-21); p.lineTo(17,-9);
      p.lineTo(-11,19); p.close(); canvas.drawPath(p,mCanvasIconPaint);
      canvas.drawLine(-12,10,16,-17,mCanvasIconPaint);
      canvas.drawLine(-16,7,-7,16,mCanvasIconPaint);
      canvas.drawLine(-12,4,-3,13,mCanvasIconPaint);
      if ("SWING".equals(kind))
      {
        canvas.drawLine(-21,-15,-8,-6,mCanvasIconPaint);
        canvas.drawLine(21,-15,8,-6,mCanvasIconPaint);
        canvas.drawLine(-21,-15,-23,-20,mCanvasIconPaint);
        canvas.drawLine(21,-15,23,-20,mCanvasIconPaint);
      }
    }
    else if ("JUMP".equals(kind))
    {
      p.moveTo(0,16); p.lineTo(0,-17); p.moveTo(0,-17); p.lineTo(-6,-9);
      p.moveTo(0,-17); p.lineTo(6,-9); p.moveTo(-2,-1);
      p.cubicTo(-9,-9,-18,-9,-22,-3); p.cubicTo(-14,-4,-9,2,-4,8);
      p.moveTo(2,-1); p.cubicTo(9,-9,18,-9,22,-3); p.cubicTo(14,-4,9,2,4,8);
      canvas.drawPath(p,mCanvasIconPaint);
      canvas.drawLine(-4,10,0,17,mCanvasIconPaint); canvas.drawLine(4,10,0,17,mCanvasIconPaint);
    }
    else if ("ACTION".equals(kind))
    {
      p.moveTo(0,-21); p.lineTo(17,-13); p.lineTo(14,8); p.lineTo(0,21);
      p.lineTo(-14,8); p.lineTo(-17,-13); p.close(); canvas.drawPath(p,mCanvasIconPaint);
      canvas.drawLine(3,-12,-5,1,mCanvasIconPaint); canvas.drawLine(-5,1,3,1,mCanvasIconPaint);
      canvas.drawLine(3,1,-2,13,mCanvasIconPaint);
    }
    else if ("CAMERA".equals(kind))
    {
      canvas.drawRoundRect(new RectF(-21,-12,21,15),4,4,mCanvasIconPaint);
      canvas.drawRect(new RectF(-9,-17,4,-12),mCanvasIconPaint);
      canvas.drawCircle(2,1,8,mCanvasIconPaint); canvas.drawCircle(2,1,3,mCanvasIconPaint);
    }
    else if ("LOCK-ON".equals(kind))
    {
      canvas.drawCircle(0,0,16,mCanvasIconPaint); canvas.drawCircle(0,0,6,mCanvasIconPaint);
      canvas.drawLine(0,-23,0,-11,mCanvasIconPaint); canvas.drawLine(0,11,0,23,mCanvasIconPaint);
      canvas.drawLine(-23,0,-11,0,mCanvasIconPaint); canvas.drawLine(11,0,23,0,mCanvasIconPaint);
    }
    else if ("MAP".equals(kind))
    {
      p.moveTo(-20,-14); p.lineTo(-7,-19); p.lineTo(7,-14); p.lineTo(20,-19);
      p.lineTo(20,14); p.lineTo(7,19); p.lineTo(-7,14); p.lineTo(-20,19); p.close();
      canvas.drawPath(p,mCanvasIconPaint); canvas.drawLine(-7,-19,-7,14,mCanvasIconPaint);
      canvas.drawLine(7,-14,7,19,mCanvasIconPaint); canvas.drawCircle(2,-2,4,mCanvasIconPaint);
    }
    else if ("POWER".equals(kind))
    {
      canvas.drawRoundRect(new RectF(-13,-16,13,19),5,5,mCanvasIconPaint);
      canvas.drawRoundRect(new RectF(-7,-22,7,-16),2,2,mCanvasIconPaint);
      canvas.drawLine(-7,-5,7,-5,mCanvasIconPaint); canvas.drawLine(-7,4,7,4,mCanvasIconPaint);
      canvas.drawLine(0,-2,0,11,mCanvasIconPaint);
    }
    else if ("ITEM".equals(kind) || "SELECT".equals(kind))
    {
      canvas.drawRoundRect(new RectF(-19,-13,19,17),3,3,mCanvasIconPaint);
      canvas.drawLine(-19,-5,19,-5,mCanvasIconPaint); canvas.drawLine(-8,-13,-8,17,mCanvasIconPaint);
      canvas.drawLine(8,-13,8,17,mCanvasIconPaint); canvas.drawLine(-5,3,5,3,mCanvasIconPaint);
      canvas.drawLine(0,-2,0,8,mCanvasIconPaint);
    }
    else
    {
      canvas.drawLine(-15,-12,15,-12,mCanvasIconPaint);
      canvas.drawLine(-15,0,15,0,mCanvasIconPaint);
      canvas.drawLine(-15,12,15,12,mCanvasIconPaint);
    }
    canvas.restore();
  }

    private void setPaintColor(Paint paint, int color)
  {
    paint.setColor(color);
    paint.setAlpha(Math.round(Color.alpha(color) * (mCanvasAlpha / 255.0f)));
  }

  private BitmapDrawable getCurrentStateBitmapDrawable()
  {
    return mPressedState ? mPressedStateBitmap : mDefaultStateBitmap;
  }

  public void setBounds(int left, int top, int right, int bottom)
  {
    if (mCanvasStyle)
      mCanvasBounds.set(left, top, right, bottom);
    else
    {
      mDefaultStateBitmap.setBounds(left, top, right, bottom);
      mPressedStateBitmap.setBounds(left, top, right, bottom);
    }
  }

  public void setOpacity(int value)
  {
    if (mCanvasStyle)
      mCanvasAlpha = Math.max(0, Math.min(255, value));
    else
    {
      mDefaultStateBitmap.setAlpha(value);
      mPressedStateBitmap.setAlpha(value);
    }
  }

  public Rect getBounds()
  {
    return mCanvasStyle ? mCanvasBounds : mDefaultStateBitmap.getBounds();
  }

  public int getWidth() { return mWidth; }
  public int getHeight() { return mHeight; }

  public void setPressedState(boolean isPressed)
  {
    if(mRole == InputOverlay.OVERLAY_MASK_TOUCH_SCREEN_SWITCH)
    {
      if(isPressed)
        mPressedState = !mPressedState;
    }
    else
      mPressedState = isPressed;
  }
}
