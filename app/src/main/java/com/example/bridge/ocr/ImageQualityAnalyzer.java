package com.example.bridge.ocr;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * Lightweight image quality evaluator checking resolution, lighting brightness,
 * and edge contrast so users get a warning before trusting blurry or dark OCR scans.
 */
public final class ImageQualityAnalyzer {

    public static class QualityReport {
        private final boolean poorQuality;
        private final String warningMessage;
        private final double averageBrightness;
        private final double contrastScore;

        public QualityReport(
                boolean poorQuality,
                String warningMessage,
                double averageBrightness,
                double contrastScore) {
            this.poorQuality = poorQuality;
            this.warningMessage = warningMessage;
            this.averageBrightness = averageBrightness;
            this.contrastScore = contrastScore;
        }

        public boolean isPoorQuality() {
            return poorQuality;
        }

        public String getWarningMessage() {
            return warningMessage;
        }

        public double getAverageBrightness() {
            return averageBrightness;
        }

        public double getContrastScore() {
            return contrastScore;
        }
    }

    private ImageQualityAnalyzer() {
        // Utility class
    }

    public static QualityReport analyzeBitmap(Bitmap bitmap) {
        if (bitmap == null) {
            return new QualityReport(
                    true,
                    "Could not inspect image quality. Please retake or pick a clearer photo.",
                    0.0,
                    0.0
            );
        }

        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int step = Math.max(1, Math.min(width, height) / 48);

        double brightnessSum = 0.0;
        double gradientSum = 0.0;
        int sampleCount = 0;

        for (int y = 0; y < height - step; y += step) {
            for (int x = 0; x < width - step; x += step) {
                int pixel = bitmap.getPixel(x, y);
                int rightPixel = bitmap.getPixel(x + step, y);
                int downPixel = bitmap.getPixel(x, y + step);

                double lum = luminance(pixel);
                double lumRight = luminance(rightPixel);
                double lumDown = luminance(downPixel);

                brightnessSum += lum;
                gradientSum += Math.abs(lum - lumRight) + Math.abs(lum - lumDown);
                sampleCount++;
            }
        }

        if (sampleCount == 0) {
            return evaluateMetrics(width, height, 0.0, 0.0);
        }

        double avgBrightness = brightnessSum / sampleCount;
        double avgGradient = gradientSum / sampleCount;
        return evaluateMetrics(width, height, avgBrightness, avgGradient);
    }

    /**
     * Pure-Java threshold evaluation so quality rules can be verified cleanly in unit tests.
     */
    public static QualityReport evaluateMetrics(
            int width,
            int height,
            double avgBrightness,
            double avgContrast) {
        if (width < 320 || height < 240) {
            return new QualityReport(
                    true,
                    "Low image resolution detected. Move closer or pick a sharper photo for accurate OCR.",
                    avgBrightness,
                    avgContrast
            );
        }
        if (avgBrightness < 42.0) {
            return new QualityReport(
                    true,
                    "Image appears too dark. Add light or enable flash and retake for clearer text recognition.",
                    avgBrightness,
                    avgContrast
            );
        }
        if (avgBrightness > 235.0) {
            return new QualityReport(
                    true,
                    "Image appears overexposed or washed out. Avoid glare and retake for better OCR accuracy.",
                    avgBrightness,
                    avgContrast
            );
        }
        if (avgContrast < 10.0) {
            return new QualityReport(
                    true,
                    "Image looks blurry or low-contrast. Hold steady and focus on the text before capturing.",
                    avgBrightness,
                    avgContrast
            );
        }
        return new QualityReport(false, "", avgBrightness, avgContrast);
    }

    private static double luminance(int pixel) {
        int r = Color.red(pixel);
        int g = Color.green(pixel);
        int b = Color.blue(pixel);
        return (0.299 * r) + (0.587 * g) + (0.114 * b);
    }
}
