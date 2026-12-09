-- US8.4: the start time of the last occurrence of a recurring booking that was booked or skipped. The scheduler
-- creates the next occurrences after it, so each one is booked or skipped once.
ALTER TABLE recurring_booking ADD COLUMN handled_until timestamptz;
