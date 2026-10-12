# Notification Service Documentation

This folder contains architecture and source-derived documentation for the notification service.

## Overview

- [architecture-overview.md](./architecture-overview.md): System purpose, stack, package map, and high-level architecture.

## Package Documentation

- [packages/controllers.md](./packages/controllers.md): REST/SSE endpoints and controller responsibilities.
- [packages/services.md](./packages/services.md): Service layer responsibilities and public methods.
- [packages/repository.md](./packages/repository.md): Mongo repositories, documents, mappers, and startup init.
- [packages/model.md](./packages/model.md): Domain entity and enums.
- [packages/dto.md](./packages/dto.md): Request/response/event DTO contracts.
- [packages/config.md](./packages/config.md): Infrastructure and security configuration.
- [packages/exception.md](./packages/exception.md): Error code model and global exception handling.

## Flow Documentation

- [flows/send-notification.md](./flows/send-notification.md): User-initiated notification creation flow.
- [flows/sse-delivery.md](./flows/sse-delivery.md): Real-time SSE delivery and Redis fan-out.
- [flows/internal-api.md](./flows/internal-api.md): Internal API-key protected event notification flow.
- [flows/user-notification-lifecycle.md](./flows/user-notification-lifecycle.md): End-to-end user lifecycle (server push, receive, mark one done/read, mark all done/read).
- [flows/stream-consumer.md](./flows/stream-consumer.md): Redis Stream consumer pipeline — cross-service event ingestion, retry, DLQ.

## Conventions Used

- Documentation is generated from `src/main/java/com/memap/notificationservice`.
- Diagrams are ASCII only.
- No Mermaid blocks are used.
