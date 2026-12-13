-- Recognition limit (인식 한도) for one account: how many photos it may have read per Korean day.
-- Null = the default from app.quota.daily-limit. The demo account uses this for its smaller limit.
alter table account add column recognition_daily_limit integer check (recognition_daily_limit >= 0);
