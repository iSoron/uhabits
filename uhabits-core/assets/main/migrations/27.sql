-- freq_type: 0=simple (default), 1=timewindow, 2=pattern
ALTER TABLE Habits ADD COLUMN freq_type INTEGER NOT NULL DEFAULT 0;
-- Time-window frequency fields (used when freq_type=1)
ALTER TABLE Habits ADD COLUMN freq_window_count INTEGER;
ALTER TABLE Habits ADD COLUMN freq_window_start_hour INTEGER;
ALTER TABLE Habits ADD COLUMN freq_window_start_min INTEGER;
ALTER TABLE Habits ADD COLUMN freq_window_end_hour INTEGER;
ALTER TABLE Habits ADD COLUMN freq_window_end_min INTEGER;
-- Pattern frequency fields (used when freq_type=2)
ALTER TABLE Habits ADD COLUMN freq_pattern_start INTEGER NOT NULL DEFAULT 0;
ALTER TABLE Habits ADD COLUMN freq_pattern_reminder_hour INTEGER NOT NULL DEFAULT 9;
ALTER TABLE Habits ADD COLUMN freq_pattern_reminder_min INTEGER NOT NULL DEFAULT 0;
-- Pattern segments (one row per segment, ordered by position)
CREATE TABLE HabitScheduleSegments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    habit_id INTEGER NOT NULL REFERENCES Habits(id),
    position INTEGER NOT NULL,
    freq_num INTEGER NOT NULL,
    freq_den INTEGER NOT NULL,
    duration_days INTEGER NOT NULL,
    stop INTEGER NOT NULL DEFAULT 0
);
