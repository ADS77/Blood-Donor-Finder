-- Quick reply templates for common messages (Bengali + English)

CREATE TABLE quick_template (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    category VARCHAR(50) NOT NULL, -- GREETING, ACCEPTANCE, DECLINE, GRATITUDE, LOCATION_ASK, etc.
    text_en TEXT NOT NULL,
    text_bn TEXT NOT NULL,
    display_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_quick_template_category ON quick_template(category, display_order) WHERE is_active = true;

-- Seed data: Common quick replies
INSERT INTO quick_template (category, text_en, text_bn, display_order) VALUES
-- Greetings
('GREETING', 'Hello! How can I help you?', 'হ্যালো! আমি কীভাবে আপনাকে সাহায্য করতে পারি?', 1),
('GREETING', 'Thanks for reaching out!', 'যোগাযোগ করার জন্য ধন্যবাদ!', 2),

-- Acceptance
('ACCEPTANCE', 'I can donate blood!', 'আমি রক্ত দিতে পারি!', 1),
('ACCEPTANCE', 'When and where do you need me?', 'কখন এবং কোথায় আমাকে দরকার?', 2),
('ACCEPTANCE', 'I''m available today', 'আমি আজ উপলব্ধ আছি', 3),

-- Decline
('DECLINE', 'Sorry, I cannot donate right now', 'দুঃখিত, আমি এই মুহূর্তে রক্ত দিতে পারব না', 1),
('DECLINE', 'I donated recently', 'আমি সম্প্রতি রক্ত দিয়েছি', 2),
('DECLINE', 'I''m not feeling well', 'আমি সুস্থ নই', 3),

-- Gratitude
('GRATITUDE', 'Thank you so much!', 'অনেক ধন্যবাদ!', 1),
('GRATITUDE', 'You saved a life today', 'আপনি আজ একটি জীবন বাঁচিয়েছেন', 2),
('GRATITUDE', 'May Allah bless you', 'আল্লাহ আপনার মঙ্গল করুন', 3),

-- Location
('LOCATION_ASK', 'What is the hospital address?', 'হাসপাতালের ঠিকানা কী?', 1),
('LOCATION_ASK', 'Can you share your location?', 'আপনার অবস্থান শেয়ার করতে পারবেন?', 2),

-- Questions
('QUESTION', 'What blood group do you need?', 'কোন রক্তের গ্রুপ দরকার?', 1),
('QUESTION', 'Is this urgent?', 'এটা কি জরুরি?', 2),
('QUESTION', 'How many bags needed?', 'কত ব্যাগ রক্ত দরকার?', 3);

COMMENT ON TABLE quick_template IS 'Localized quick reply templates for faster chat responses';
COMMENT ON COLUMN quick_template.category IS 'Template category for filtering';
