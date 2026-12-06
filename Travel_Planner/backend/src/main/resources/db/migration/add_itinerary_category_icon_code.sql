-- Run once before deploying a Backend version with icon_code in production.
-- Existing rows receive the valid fallback identifier without changing their category data.
ALTER TABLE itinerary_categories
    ADD COLUMN icon_code VARCHAR(100) NOT NULL DEFAULT 'category' AFTER description;
