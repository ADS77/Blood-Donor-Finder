-- Pre-acceptance Q&A: donors can ask questions before accepting an invitation

CREATE TABLE donor_question (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invitation_id UUID NOT NULL REFERENCES invitation(id) ON DELETE CASCADE,
    donor_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    requester_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    question TEXT NOT NULL,
    answer TEXT,
    asked_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    answered_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_donor_question_invitation ON donor_question(invitation_id);
CREATE INDEX idx_donor_question_donor ON donor_question(donor_id);
CREATE INDEX idx_donor_question_requester ON donor_question(requester_id);
CREATE INDEX idx_donor_question_unanswered ON donor_question(requester_id, answered_at) WHERE answered_at IS NULL;

COMMENT ON TABLE donor_question IS 'Pre-acceptance Q&A between donor and requester';
COMMENT ON COLUMN donor_question.answer IS 'Requester response to donor question';
