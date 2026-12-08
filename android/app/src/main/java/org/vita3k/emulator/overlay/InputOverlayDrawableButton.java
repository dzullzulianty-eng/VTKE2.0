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
    if (mCanvasBounds.isEmpty())
      return;

    float width = mWidth;
    float height = mHeight;
    float inset = Math.max(2.0f, Math.min(width, height) * 0.035f);
    float centerX = width * 0.5f;
    float centerY = height * 0.5f;

    canvas.save();
    canvas.translate(mCanvasBounds.left, mCanvasBounds.top);
    canvas.scale(mCanvasBounds.width() / width, mCanvasBounds.height() / height);

    setPaintColor(mCanvasShadowPaint, 0x90000000);
    setPaintColor(mCanvasFillPaint, mPressedState ? 0xF45C321F : 0xEB111923);
    setPaintColor(mCanvasStrokePaint, mPressedState ? 0xFFFFD08A : 0xFFD0A35A);
    setPaintColor(mCanvasInnerPaint, mPressedState ? 0xCCFFB15B : 0x668EA2B5);
    setPaintColor(mCanvasTextPaint, Color.WHITE);

    if (mCanvasShoulder)
    {
      RectF panel = new RectF(inset, inset, width - inset, height - inset);
      float radius = height * 0.22f;
      canvas.drawRoundRect(new RectF(inset, inset + height * 0.035f,
              width - inset, height - inset + height * 0.035f), radius, radius, mCanvasShadowPaint);
      canvas.drawRoundRect(panel, radius, radius, mCanvasFillPaint);
      mCanvasStrokePaint.setStyle(Paint.Style.STROKE);
      mCanvasStrokePaint.setStrokeWidth(Math.max(2.0f, height * 0.025f));
      canvas.drawRoundRect(panel, radius, radius, mCanvasStrokePaint);
      mCanvasInnerPaint.setStyle(Paint.Style.STROKE);
      mCanvasInnerPaint.setStrokeWidth(Math.max(1.0f, height * 0.012f));
      canvas.drawRoundRect(new RectF(inset * 2.0f, inset * 2.0f,
              width - inset * 2.0f, height - inset * 2.0f),
              radius * 0.72f, radius * 0.72f, mCanvasInnerPaint);

      mCanvasTextPaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
      mCanvasTextPaint.setTextSize(height * 0.34f);
      canvas.drawText(mCanvasPrimaryLabel, centerX, height * 0.51f, mCanvasTextPaint);
      mCanvasTextPaint.setColor(0xFFFFC77B);
      mCanvasTextPaint.setAlpha(mCanvasAlpha);
      mCanvasTextPaint.setTextSize(height * 0.135f);
      mCanvasTextPaint.setLetterSpacingCompat(0f);
      canvas.drawText(mCanvasCaption, centerX, height * 0.82f, mCanvasTextPaint);
    }
    else
    {
      float radius = Math.min(width, height) * 0.455f;
      canvas.drawCircle(centerX, centerY + inset * 0.55f, radius + inset * 0.4f, mCanvasShadowPaint);
      canvas.drawCircle(centerX, centerY, radius, mCanvasStrokePaint);
      canvas.drawCircle(centerX, centerY, radius - inset * 1.2f, mCanvasFillPaint);
      mCanvasInnerPaint.setStyle(Paint.Style.STROKE);
      mCanvasInnerPaint.setStrokeWidth(Math.max(1.5f, radius * 0.035f));
      canvas.drawCircle(centerX, centerY, radius * 0.76f, mCanvasInnerPaint);

      mCanvasTextPaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
      mCanvasTextPaint.setTextSize(height * 0.36f);
      canvas.drawText(mCanvasPrimaryLabel, centerX, height * 0.57f, mCanvasTextPaint);
      mCanvasTextPaint.setColor(0xFFFFC77B);
      mCanvasTextPaint.setAlpha(mCanvasAlpha);
      mCanvasTextPaint.setTextSize(height * 0.125f);
      canvas.drawText(mCanvasCaption, centerX, height * 0.81f, mCanvasTextPaint);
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
