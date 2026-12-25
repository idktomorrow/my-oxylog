-- A short free-text note with a reading (메모), e.g. "계단 올라온 직후". Optional.
alter table reading add column memo text check (char_length(memo) <= 200);
