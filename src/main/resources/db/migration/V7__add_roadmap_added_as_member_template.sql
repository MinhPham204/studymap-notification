INSERT INTO notification_templates (id, template_key, title, content, notification_type, created_at)
VALUES
    (UUID(), 'ROADMAP_ADDED_AS_MEMBER', 'Added to a Roadmap',
     '${senderName} added you to the roadmap "${roadmapName}" as a ${role}.', 'ROADMAP', NOW());
