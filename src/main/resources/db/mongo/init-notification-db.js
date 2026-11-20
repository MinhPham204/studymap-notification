/**
 * Khoi tao database MongoDB theo source code Notification Service hien tai.
 * Chay tu thu muc goc StudyMap (can mongosh tren may):
 * mongosh "mongodb://localhost:27017/?directConnection=true" --file notification-serice/src/main/resources/db/mongo/init-notification-db.js
 *
 * Database: notification-db
 *   notifications          : thong bao gui cho nguoi dung
 *   notification_templates : 16 mau thong bao mac dinh
 *
 * Chay lai an toan: khong xoa du lieu, khong ghi de template da ton tai.
 * Day la script khoi tao, khong phai ban export du lieu dang chay.
 * Spring Boot khong tu dong chay file nay; MongoPersistenceInitializer
 * van la noi khoi tao index va template khi service khoi dong.
 */

(() => {
  const { randomUUID } = require("crypto");
  const notificationDb = db.getSiblingDB("notification-db");

  // 1. COLLECTIONS
  // MongoDB linh hoat schema. Cac truong duoi day mo ta Java documents,
  // khong ap dat JSON Schema validator moi len ung dung.
  // _id cua ung dung la String (UUID), khong phai BSON UUID/ObjectId.
  // createdAt, updatedAt, readAt, deletedAt la BSON Date khi duoc luu.
  // Spring Data co the ghi them truong _class de luu Java type.
  // Channel: SYSTEM | EMAIL
  // NotificationType: SYSTEM | ROADMAP | QUIZ | PAYMENT | PROFILE

  /* notifications -- NotificationDocument extends MongoAuditableDocument
   * {
   *   _id: String,
   *   title: String,
   *   content: String,
   *   sender: String,
   *   receiver: String,
   *   channel: String,
   *   read: Boolean,
   *   readAt: Date | null,
   *   referenceId: String | null,
   *   referenceType: String | null,
   *   streamMessageId: String | null,
   *   createdAt: Date,
   *   updatedAt: Date
   * }
   * Khong chen thong bao mau de tranh tao thong bao gia cho nguoi dung.
   */

  /* notification_templates -- NotificationTemplateDocument
   * {
   *   _id: String,
   *   template_key: String,    // Java: templateKey, @Field("template_key")
   *   title: String,
   *   content: String,         // placeholder dung cu phap {{variable}}
   *   channel: String,
   *   notificationType: String,
   *   deleted: Boolean,
   *   deletedAt: Date | null,
   *   deletedBy: String | null,
   *   createdAt: Date,
   *   updatedAt: Date
   * }
   */

  for (const collectionName of ["notifications", "notification_templates"]) {
    if (!notificationDb.getCollectionNames().includes(collectionName)) {
      notificationDb.createCollection(collectionName);
    }
  }

  // 2. INDEXES -- giong cac index duoc tao boi MongoPersistenceInitializer.
  // MongoDB tu tao unique index _id_ cho moi collection.
  notificationDb.notifications.createIndex(
    { receiver: 1, createdAt: -1 },
    { name: "idx_notifications_receiver_created_at_desc" }
  );
  notificationDb.notification_templates.createIndex(
    { template_key: 1 },
    { name: "template_key_1", unique: true }
  );
  // NotificationDocument con khai bao @Indexed cho receiver va
  // @Indexed(unique=true, sparse=true) cho streamMessageId.
  // Script khong tu them hai index nay: cau hinh hien tai khong bat
  // auto-index-creation va initializer Java khong tao chung explicitly.

  // 3. DEFAULT TEMPLATES -- dong bo voi defaultTemplates() trong Java.
  const templates = [
    {
      template_key: "SYSTEM_ANNOUNCEMENT", title: "System Announcement",
      content: "{{message}}", notificationType: "SYSTEM"
    },
    {
      template_key: "SYSTEM_MAINTENANCE", title: "Scheduled Maintenance",
      content: "System maintenance scheduled at {{scheduledAt}}. {{message}}", notificationType: "SYSTEM"
    },
    {
      template_key: "ROADMAP_COMPLETED", title: "Roadmap Completed",
      content: 'Congratulations! You have completed the roadmap "{{roadmapName}}".', notificationType: "ROADMAP"
    },
    {
      template_key: "ROADMAP_SHARED", title: "Roadmap Shared With You",
      content: '{{senderName}} shared the roadmap "{{roadmapName}}" with you as {{role}}.', notificationType: "ROADMAP"
    },
    {
      template_key: "ROADMAP_ADDED_AS_MEMBER", title: "You've been added to a roadmap",
      content: "You've been added to {{roadmapName}} as {{role}}.", notificationType: "ROADMAP"
    },
    {
      template_key: "ROADMAP_NODE_COMPLETED", title: "Node Completed",
      content: 'You completed the node "{{nodeName}}" in roadmap "{{roadmapName}}".', notificationType: "ROADMAP"
    },
    {
      template_key: "QUIZ_COMPLETED", title: "Quiz Completed",
      content: 'You scored {{score}}% on the quiz "{{quizName}}".', notificationType: "QUIZ"
    },
    {
      template_key: "QUIZ_NEW_AVAILABLE", title: "New Quiz Available",
      content: 'A new quiz "{{quizName}}" is available for you.', notificationType: "QUIZ"
    },
    {
      template_key: "PAYMENT_SUCCESS", title: "Payment Successful",
      content: "Your payment of {{amount}} {{currency}} was successful. Order ID: {{orderId}}.", notificationType: "PAYMENT"
    },
    {
      template_key: "PAYMENT_FAILED", title: "Payment Failed",
      content: "Your payment of {{amount}} {{currency}} failed. Please try again.", notificationType: "PAYMENT"
    },
    {
      template_key: "PROFILE_UPDATED", title: "Profile Updated",
      content: "Your profile has been updated successfully.", notificationType: "PROFILE"
    },
    {
      template_key: "PROFILE_WELCOME", title: "Welcome to StudyMap",
      content: "Welcome {{name}}! Your account has been created successfully.", notificationType: "PROFILE"
    },
    {
      template_key: "PASSWORD_CHANGED", title: "Password Changed",
      content: "Your password was changed successfully. If you did not make this change, please contact support immediately.", notificationType: "PROFILE"
    },
    {
      template_key: "PASSWORD_RESET_REQUESTED", title: "Password Reset Requested",
      content: "A password reset was requested for your account. Use this code: {{resetCode}}. It expires in {{expiresIn}}.", notificationType: "PROFILE"
    },
    {
      template_key: "ROADMAP_ROLE_ASSIGNED", title: "Role Assigned on Roadmap",
      content: 'You have been assigned the role "{{role}}" on the roadmap "{{roadmapName}}" by {{senderName}}.', notificationType: "ROADMAP"
    },
    {
      template_key: "ROADMAP_ACCESS_REMOVED", title: "Roadmap Access Removed",
      content: 'Your access to the roadmap "{{roadmapName}}" has been removed by {{senderName}}.', notificationType: "ROADMAP"
    },
    {
      template_key: "ROADMAP_UPDATED", title: "Roadmap updated",
      content: "{{changeSummary}} Open the roadmap to see the current content.", notificationType: "ROADMAP"
    }
  ];

  for (const template of templates) {
    const now = new Date();
    notificationDb.notification_templates.updateOne(
      { template_key: template.template_key },
      {
        $setOnInsert: {
          ...template,
          _id: randomUUID(),
          channel: "SYSTEM",
          deleted: false,
          createdAt: now,
          updatedAt: now
        }
      },
      { upsert: true }
    );
  }

  print("Initialized database: " + notificationDb.getName());
  print("Default templates present: " + notificationDb.notification_templates.countDocuments({
    template_key: { $in: templates.map(template => template.template_key) }
  }));
})();
