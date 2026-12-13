package com.myoxylog.calendar;

import java.time.LocalDate;

/**
 * One Korean day that has readings. {@code thumbnailPhotoId} is the photo of the latest reading of
 * that day that still has one; null when no reading of the day has a photo.
 */
public record CalendarDay(LocalDate date, int readingCount, Long thumbnailPhotoId) {}
