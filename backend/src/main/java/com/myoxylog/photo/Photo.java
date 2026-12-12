package com.myoxylog.photo;

/** A stored photo row. Paths are relative to app.photo.dir. */
record Photo(long id, long accountId, String imagePath, String thumbnailPath) {}
