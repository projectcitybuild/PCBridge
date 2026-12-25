rootProject.name = "pcbridge"

include(
    "core:observability",
    "core:utils",
    "core:file-storage",
    "core:local-config",
    "core:date-time",
    "core:pagination",
    "core:support:component",
    "core:support:java",
    "core:l10n",
    "core:pcbridge-api",
    "core:outbox",
    "core:persistence-sqlite",
    "core:permissions",
    "core:support:tests",
    "core:validation",
)

include(
    "platform:paper",
    "platform:web-server",
)

include(
    "app:paper-plugin",
    "app:engine",
    "app:engine-api",
)

include(
    "shared:cooldowns",
    "shared:page-components",
    "shared:scheduling",
    "shared:teleporter",
)

include("runtime")

include("persistence:sqlite")

include(
    "integrations:dynmap",
    "integrations:luckperms",
    "integrations:essentials",
)

include(
    "features:afk",
    "features:announcements",
    "features:bans",
    "features:building",
    "features:builds",
    "features:chat-badge",
    "features:audit",
    "features:chat-formatting",
    "features:config",
    "features:cosmetics",
    "features:discord-bridge",
    "features:gameplay",
    "features:homes",
    "features:mail",
    "features:maintenance",
    "features:moderate",
    "features:nickname",
    "features:onboarding",
    "features:outbox",
    "features:perks",
    "features:pim",
    "features:register",
    "features:roles",
    "features:server-links",
    "features:spawns",
    "features:staff-chat",
    "features:stats",
    "features:sync",
    "features:teleportation",
    "features:votes",
    "features:warnings",
    "features:warps",
    "features:worlds",
    "features:watchdog",
    "features:workstations",
)
