-- FULLTEXT index for mobile / ops search over alert title + message. Uses
-- the default ngram-less InnoDB FULLTEXT engine; words < 3 chars are ignored
-- unless ft_min_word_len is lowered on the server.
ALTER TABLE bt_alert_event
    ADD FULLTEXT KEY ft_alert_title_message (title, message);
