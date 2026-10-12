# Repository and Persistence

Packages: `repository`, `repository.document`, `repository.mapper`, `repository.init`

## Persistence Diagram (ASCII)

```text
+------------------------------+
| Notification (domain model)  |
+------------------------------+
              |
              | toDocument / toDomain
              v
+------------------------------+
| NotificationPersistenceMapper|
+------------------------------+
              |
              v
+------------------------------+      +----------------------+
| NotificationDocument         | ---> | notifications        |
| @Document("notifications")  |      | collection           |
+------------------------------+      +----------------------+

+------------------------------+      +----------------------+
| NotificationTemplateDocument | ---> | notification_templates|
| @Document(...)               |      | collection            |
+------------------------------+      +----------------------+
```

## Repositories

### NotificationMongoRepository

Extends `MongoRepository<NotificationDocument, String>`

- `findByReceiver(String receiver, Pageable pageable)`
- `findByReceiverAndReadFalse(String receiver)`

### NotificationTemplateMongoRepository

Extends `MongoRepository<NotificationTemplateDocument, String>`

- `findByTemplateKey(String templateKey)`

## Documents

### MongoAuditableDocument

Base class with:

- `createdAt` (`@CreatedDate`)
- `updatedAt` (`@LastModifiedDate`)

### NotificationDocument

Fields:

- `id`, `title`, `content`, `sender`, `receiver`, `channel`, `read`, `readAt`
- `receiver` is indexed (`@Indexed`)
- Inherits `createdAt`, `updatedAt`

### NotificationTemplateDocument

Fields:

- `id`, `templateKey`, `title`, `content`, `channel`, `notificationType`
- Soft-delete fields: `deleted`, `deletedAt`, `deletedBy`
- `templateKey` is unique indexed field
- Inherits `createdAt`, `updatedAt`

## Mapper

### NotificationPersistenceMapper

- `toDocument(Notification)`
- `toDomain(NotificationDocument)`

## Startup Initialization

### MongoPersistenceInitializer

On startup (when `app.mongodb.initialize-on-startup=true`):

- Pings MongoDB
- Ensures `receiver` index for notifications
- Ensures unique `template_key` index for templates
- Seeds default templates if missing
