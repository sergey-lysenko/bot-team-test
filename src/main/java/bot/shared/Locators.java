package bot.shared;

/**
 * Plain, readable locator keys matching {@code src/main/resources/locators} 1:1.
 * Verified at build time by {@code SuiteGuardrailTest}.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record Locators() {

    // App Shell & Navigation (MainLayout)
    public static final String APP_LAYOUT = "App Layout";
    public static final String DRAWER_TOGGLE = "Drawer Toggle";
    public static final String DRAWER_OPENED = "Drawer Opened";
    public static final String BRAND_TITLE = "Brand Title";
    public static final String NAVBAR_VERSION_BADGE = "Navbar Version Badge";
    public static final String NAVBAR_INSTANCE_BADGE = "Navbar Instance Badge";
    public static final String NAVBAR_METRICS_WIDGET = "Navbar Metrics Widget";
    public static final String NAVBAR_METRICS_CPU = "Navbar Metrics Cpu";
    public static final String NAVBAR_METRICS_RAM = "Navbar Metrics Ram";
    public static final String DRAWER_NAV_BY_HREF = "Drawer Nav By Href";
    public static final String DRAWER_WORKSPACE_LINK = "Drawer Workspace Link";
    public static final String DRAWER_THEME_FOOTER = "Drawer Theme Footer";
    public static final String NAV_PENDING_PROPOSALS_BADGE = "Nav Pending Proposals Badge";
    public static final String LIGHTS_OUT_BUTTON = "Lights Out Button";
    public static final String LIGHTS_OUT_DIALOG = "Lights Out Dialog";
    public static final String LIGHTS_OUT_AGENTS_LIST = "Lights Out Agents List";
    public static final String LIGHTS_OUT_AGENT_CHECKBOX = "Lights Out Agent Checkbox";
    public static final String LIGHTS_OUT_SNAPSHOT_NAME = "Lights Out Snapshot Name";
    public static final String LIGHTS_OUT_WAIT_ALL = "Lights Out Wait All";
    public static final String LIGHTS_OUT_GEN_SNAPSHOT = "Lights Out Gen Snapshot";
    public static final String LIGHTS_OUT_OPEN_PRINT = "Lights Out Open Print";
    public static final String LIGHTS_OUT_EXPORT_SQL = "Lights Out Export Sql";
    public static final String LIGHTS_OUT_INCLUDE_SQL_GIT = "Lights Out Include Sql Git";
    public static final String LIGHTS_OUT_COMMIT_TOGGLE = "Lights Out Commit Toggle";
    public static final String LIGHTS_OUT_COMMIT_MSG = "Lights Out Commit Msg";
    public static final String LIGHTS_OUT_COMMIT_AGENTS = "Lights Out Commit Agents";
    public static final String LIGHTS_OUT_DIRTY_REPOS = "Lights Out Dirty Repos";
    public static final String LIGHTS_OUT_NOTE = "Lights Out Note";
    public static final String LIGHTS_OUT_RUN_BUTTON = "Lights Out Run Button";
    public static final String NAVBAR_SELECT = "Navbar Select";
    public static final String NAVBAR_CLI_PILL = "Navbar Cli Pill";
    public static final String NAVBAR_JIRA_PILL = "Navbar Jira Pill";
    public static final String NAVBAR_RUNNING_PILL = "Navbar Running Pill";
    public static final String NAVBAR_ANALYTICS_LINK = "Navbar Analytics Link";
    public static final String NAVBAR_PAUSE_BUTTON = "Navbar Pause Button";
    public static final String NAVBAR_BACKOFF_PILL = "Navbar Backoff Pill";
    public static final String NAVBAR_MOBILE_TOGGLE = "Navbar Mobile Toggle";
    public static final String NAVBAR_BAR = "Navbar Bar";
    public static final String NAVBAR_RIGHT = "Navbar Right";

    // Overlays & Dialogs
    public static final String OPENED_OVERLAY = "Opened Overlay";
    public static final String OPENED_DIALOG = "Opened Dialog";
    public static final String DIALOG_BY_HEADER = "Dialog By Header";
    public static final String DIALOG_BUTTON = "Dialog Button";
    public static final String DIALOG_TEXT_FIELD_BY_LABEL = "Dialog Text Field By Label";
    public static final String DIALOG_TEXT_INPUT_BY_LABEL = "Dialog Text Input By Label";
    public static final String DIALOG_LABELS_AND_HELPERS = "Dialog Labels And Helpers";
    public static final String DIALOG_TEXT_AREA = "Dialog Text Area";
    public static final String DIALOG_TEXT_AREA_INPUT = "Dialog Text Area Input";
    public static final String DIALOG_MARKDOWN_PREVIEW = "Dialog Markdown Preview";
    public static final String DIALOG_MONO_PATH = "Dialog Mono Path";
    public static final String NOTIFICATION_TOAST = "Notification Toast";
    public static final String PDF_LIGHTBOX = "Pdf Lightbox";
    public static final String PDF_LIGHTBOX_IFRAME = "Pdf Lightbox Iframe";
    public static final String PDF_LIGHTBOX_DOWNLOAD_LINK = "Pdf Lightbox Download Link";
    public static final String PDF_LIGHTBOX_OPEN_LINK = "Pdf Lightbox Open Link";
    public static final String PDF_LIGHTBOX_CLOSE_BUTTON = "Pdf Lightbox Close Button";
    public static final String IMAGE_LIGHTBOX = "Image Lightbox";
    public static final String IMAGE_LIGHTBOX_CLOSE_BUTTON = "Image Lightbox Close Button";

    // Workspace View & Agent Panels
    public static final String JIRA_COLUMN = "Jira Column";
    public static final String JIRA_COLUMN_TITLE = "Jira Column Title";
    public static final String JIRA_COLUMN_SUBTITLE = "Jira Column Subtitle";
    public static final String JIRA_NEW_ISSUE_BUTTON = "Jira New Issue Button";
    public static final String JIRA_REFRESH_BUTTON = "Jira Refresh Button";
    public static final String JIRA_SEARCH_FIELD = "Jira Search Field";
    public static final String JIRA_SEARCH_INPUT = "Jira Search Input";
    public static final String JIRA_SEARCH_GO_BUTTON = "Jira Search Go Button";
    public static final String JIRA_LOADING_MARKER = "Jira Loading Marker";
    public static final String JIRA_ISSUE_CARD = "Jira Issue Card";
    public static final String JIRA_HANDOFF_CHECKBOX = "Jira Handoff Checkbox";
    public static final String JIRA_COMMENT_BUTTON = "Jira Comment Button";
    public static final String AGENT_PANEL = "Agent Panel";
    public static final String AGENT_CHAT_LOG = "Agent Chat Log";
    public static final String AGENT_MEMORY_BUTTON = "Agent Memory Button";
    public static final String AGENT_CHIP = "Agent Chip";
    public static final String AGENT_COMPOSER_INPUT = "Agent Composer Input";
    public static final String AGENT_STATUS_PILL = "Agent Status Pill";
    public static final String AGENT_SLEEPINESS_BADGE = "Agent Sleepiness Badge";
    public static final String AGENT_REPO_LABEL = "Agent Repo Label";
    public static final String AGENT_SLEEP_BUTTON = "Agent Sleep Button";
    public static final String AGENT_WAKE_FRESH_BUTTON = "Agent Wake Fresh Button";
    public static final String AGENT_SEND_BUTTON = "Agent Send Button";
    public static final String AGENT_ATTACH_BUTTON = "Agent Attach Button";
    public static final String AGENT_ATTACH_FILE_INPUT = "Agent Attach File Input";
    public static final String AGENT_ATTACH_TRAY = "Agent Attach Tray";
    public static final String AGENT_ATTACH_CHIP = "Agent Attach Chip";
    public static final String AGENT_ATTACH_PDF_BADGE = "Agent Attach Pdf Badge";
    public static final String AGENT_ATTACH_REMOVE_BUTTON = "Agent Attach Remove Button";
    public static final String AGENT_ARCHIVE_BUTTON = "Agent Archive Button";
    public static final String AGENT_QUEUE_BUTTON = "Agent Queue Button";
    public static final String AGENT_QUEUE_PANEL = "Agent Queue Panel";
    public static final String QUEUE_ITEM = "Queue Item";
    public static final String QUEUE_PAUSED_BADGE = "Queue Paused Badge";
    public static final String QUEUE_RUN_NEXT_BUTTON = "Queue Run Next Button";
    public static final String QUEUE_CLEAR_BUTTON = "Queue Clear Button";
    public static final String QUEUE_ITEM_UP_BUTTON = "Queue Item Up Button";
    public static final String QUEUE_ITEM_DOWN_BUTTON = "Queue Item Down Button";
    public static final String QUEUE_ITEM_EDIT_BUTTON = "Queue Item Edit Button";
    public static final String QUEUE_ITEM_REMOVE_BUTTON = "Queue Item Remove Button";
    public static final String NOT_FOUND_CARD = "Not Found Card";
    public static final String NOT_FOUND_TITLE = "Not Found Title";
    public static final String NOT_FOUND_BUTTON = "Not Found Button";
    public static final String WORKSPACE_PANE_BAR = "Workspace Pane Bar";
    public static final String WORKSPACE_PANE_ALL = "Workspace Pane All";
    public static final String WORKSPACE_PANE_JIRA = "Workspace Pane Jira";
    public static final String WORKSPACE_PANE_AGENT = "Workspace Pane Agent";

    // Meeting Room View
    public static final String MEETING_HEADER = "Meeting Header";
    public static final String MEETING_ROSTER_HEADER = "Meeting Roster Header";
    public static final String MEETING_ROSTER_ITEM = "Meeting Roster Item";
    public static final String MEETING_ROSTER_ITEM_BY_AGENT = "Meeting Roster Item By Agent";
    public static final String MEETING_ROSTER_SELECTED = "Meeting Roster Selected";
    public static final String MEETING_SELECT_ALL_BUTTON = "Meeting Select All Button";
    public static final String MEETING_SELECT_NONE_BUTTON = "Meeting Select None Button";
    public static final String MEETING_PUSH_PILL = "Meeting Push Pill";
    public static final String MEETING_AMBIENT_PILL = "Meeting Ambient Pill";
    public static final String MEETING_MSG_COUNT_PILL = "Meeting Msg Count Pill";
    public static final String MEETING_CHAT_LOG = "Meeting Chat Log";
    public static final String MEETING_CHAT_LOG_TESTID = "Meeting Chat Log TestId";
    public static final String MEETING_MESSAGE_CARD = "Meeting Message Card";
    public static final String MEETING_MESSAGE_HEADER = "Meeting Message Header";
    public static final String MEETING_WAKE_TOOLTIP = "Meeting Wake Tooltip";
    public static final String MEETING_NOTIFY_BAR = "Meeting Notify Bar";
    public static final String MEETING_COMPOSER_INPUT = "Meeting Composer Input";
    public static final String MEETING_ATTACH_BUTTON = "Meeting Attach Button";
    public static final String MEETING_ATTACH_FILE_INPUT = "Meeting Attach File Input";
    public static final String MEETING_ATTACH_TRAY = "Meeting Attach Tray";
    public static final String MEETING_ATTACH_CHIP = "Meeting Attach Chip";
    public static final String MEETING_ATTACH_PDF_BADGE = "Meeting Attach Pdf Badge";
    public static final String MEETING_ATTACH_IMAGE_THUMB = "Meeting Attach Image Thumb";
    public static final String MEETING_ATTACH_REMOVE_BUTTON = "Meeting Attach Remove Button";
    public static final String MEETING_CHAT_ATTACHMENT_LINK = "Meeting Chat Attachment Link";
    public static final String MEETING_CHAT_ATTACHMENT_IMAGE = "Meeting Chat Attachment Image";
    public static final String MEETING_SEND_BUTTON = "Meeting Send Button";
    public static final String MEETING_CLEAR_BUTTON = "Meeting Clear Button";
    public static final String MEETING_CHANNEL_LIST = "Meeting Channel List";
    public static final String MEETING_CHANNEL_ITEM = "Meeting Channel Item";
    public static final String MEETING_CHANNEL_BY_ID = "Meeting Channel By Id";
    public static final String MEETING_NEW_CHANNEL_BUTTON = "Meeting New Channel Button";
    public static final String MEETING_SHOW_ARCHIVED_CHECKBOX = "Meeting Show Archived Checkbox";
    public static final String MEETING_CHANNEL_SETTINGS_BUTTON = "Meeting Channel Settings Button";
    public static final String MEETING_CHANNEL_PAUSE_BANNER = "Meeting Channel Pause Banner";
    public static final String MEETING_GLOBAL_PAUSE_BANNER = "Meeting Global Pause Banner";
    public static final String MEETING_GLOBAL_RESUME_BUTTON = "Meeting Global Resume Button";
    public static final String MEETING_CHANNEL_ARCHIVED_BANNER = "Meeting Channel Archived Banner";
    public static final String MEETING_NEW_CHANNEL_MEMBERS = "Meeting New Channel Members";
    public static final String MEETING_NEW_CHANNEL_SLUG = "Meeting New Channel Slug";
    public static final String MEETING_NEW_CHANNEL_TITLE = "Meeting New Channel Title";
    public static final String MEETING_NEW_CHANNEL_PURPOSE = "Meeting New Channel Purpose";
    public static final String MEETING_NEW_CHANNEL_HOPS = "Meeting New Channel Hops";
    public static final String MEETING_EDIT_CHANNEL_HOPS = "Meeting Edit Channel Hops";
    public static final String MEETING_PANE_BAR = "Meeting Pane Bar";
    public static final String MEETING_PANE_ALL = "Meeting Pane All";
    public static final String MEETING_PANE_CHAT = "Meeting Pane Chat";
    public static final String MEETING_PANE_SIDEBAR = "Meeting Pane Sidebar";
    public static final String MEETING_SIDEBAR = "Meeting Sidebar";
    public static final String MEETING_CHAT_COL = "Meeting Chat Col";

    // Team Admin View
    public static final String SECTION_HEADING_EXACT = "Section Heading Exact";
    public static final String PAGE_HEADER_TITLE = "Page Header Title";
    public static final String ADD_WORKSPACE_BUTTON = "Add Workspace Button";
    public static final String ADD_AGENT_BUTTON = "Add Agent Button";
    public static final String WORKSPACES_GRID = "Workspaces Grid";
    public static final String AGENTS_GRID = "Agents Grid";
    public static final String WORKSPACES_GRID_FIRST_EDIT = "Workspaces Grid First Edit";
    public static final String AGENTS_GRID_FIRST_EDIT = "Agents Grid First Edit";
    public static final String TEAM_QUOTA_PILL = "Team Quota Pill";
    public static final String TEAM_SPAWN_BUTTON = "Team Spawn Button";
    public static final String TEAM_PROPOSALS_SECTION = "Team Proposals Section";
    public static final String TEAM_PROPOSALS_GRID = "Team Proposals Grid";
    public static final String SPAWN_ROLE_INPUT = "Spawn Role Input";
    public static final String SPAWN_NAME_INPUT = "Spawn Name Input";
    public static final String SPAWN_PURPOSE_INPUT = "Spawn Purpose Input";
    public static final String SPAWN_SUBMIT_BUTTON = "Spawn Submit Button";
    public static final String PROPOSAL_REVIEW_BUTTON = "Proposal Review Button";
    public static final String PROPOSAL_REJECT_BUTTON = "Proposal Reject Button";
    public static final String TEAM_EXPORT_CONFIG_BUTTON = "Team Export Config Button";
    public static final String EXPORT_CONFIG_TARGET_INPUT = "Export Config Target Input";
    public static final String EXPORT_CONFIG_COPY_PROMPTS = "Export Config Copy Prompts";
    public static final String EXPORT_CONFIG_SUBMIT_BUTTON = "Export Config Submit Button";
    public static final String SYNC_CONFIG_BUTTON = "Sync Config Button";
    public static final String EXPORT_CONFIG_YAML_PREVIEW = "Export Config Yaml Preview";

    // Session Archive View
    public static final String ARCHIVE_SUMMARY_PILL = "Archive Summary Pill";
    public static final String ARCHIVE_SYNC_BUTTON = "Archive Sync Button";
    public static final String ARCHIVE_AGENT_FILTER = "Archive Agent Filter";
    public static final String ARCHIVE_STATUS_FILTER = "Archive Status Filter";
    public static final String ARCHIVE_SEARCH_INPUT = "Archive Search Input";
    public static final String ARCHIVE_SESSION_LIST = "Archive Session List";
    public static final String ARCHIVE_SESSION_ITEM = "Archive Session Item";
    public static final String ARCHIVE_TRANSCRIPT_LOG = "Archive Transcript Log";
    public static final String ARCHIVE_DOWNLOAD_MD_BUTTON = "Archive Download Md Button";
    public static final String ARCHIVE_PRINT_BUTTON = "Archive Print Button";

    // Data Storage View
    public static final String STORAGE_DIR_PILL = "Storage Dir Pill";
    public static final String STORAGE_REFRESH_BUTTON = "Storage Refresh Button";
    public static final String STORAGE_METRIC_CARD = "Storage Metric Card";
    public static final String STORAGE_BUCKETS_GRID = "Storage Buckets Grid";
    public static final String STORAGE_TABLES_GRID = "Storage Tables Grid";
    public static final String STORAGE_LARGEST_GRID = "Storage Largest Grid";
    public static final String STORAGE_BACKUP_PANEL = "Storage Backup Panel";
    public static final String STORAGE_BACKUP_STATUS_PILL = "Storage Backup Status Pill";
    public static final String STORAGE_BACKUP_NOW_BUTTON = "Storage Backup Now Button";
    public static final String STORAGE_BACKUP_RELOAD_BUTTON = "Storage Backup Reload Button";
    public static final String STORAGE_BACKUP_PROGRESS = "Storage Backup Progress";
    public static final String STORAGE_BACKUP_GOOGLE_BAR = "Storage Backup Google Bar";
    public static final String STORAGE_BACKUP_GOOGLE_PILL = "Storage Backup Google Pill";
    public static final String STORAGE_BACKUP_GOOGLE_CONNECT_BUTTON = "Storage Backup Google Connect Button";
    public static final String STORAGE_BACKUP_GOOGLE_DISCONNECT_BUTTON = "Storage Backup Google Disconnect Button";
    public static final String STORAGE_BACKUP_PROVIDER = "Storage Backup Provider";
    public static final String STORAGE_BACKUP_DRIVE_FOLDER = "Storage Backup Drive Folder";
    public static final String STORAGE_BACKUP_LOCAL_DIR = "Storage Backup Local Dir";
    public static final String STORAGE_BACKUP_KEEP_COUNT = "Storage Backup Keep Count";
    public static final String STORAGE_BACKUP_CRON = "Storage Backup Cron";
    public static final String STORAGE_BACKUP_SCHEDULE_ENABLED = "Storage Backup Schedule Enabled";
    public static final String STORAGE_BACKUP_ON_LIGHTS_OUT = "Storage Backup On Lights Out";
    public static final String STORAGE_BACKUP_INCLUDE_RUNS = "Storage Backup Include Runs";
    public static final String STORAGE_BACKUP_SAVE_BUTTON = "Storage Backup Save Button";
    public static final String STORAGE_BACKUPS_GRID = "Storage Backups Grid";
    public static final String STORAGE_BACKUP_FIRST_RESTORE_BUTTON = "Storage Backup First Restore Button";
    public static final String STORAGE_BACKUP_FIRST_DELETE_BUTTON = "Storage Backup First Delete Button";

    // Runs View
    public static final String RUNS_METRIC_CARD = "Runs Metric Card";
    public static final String RUNS_REFRESH_BUTTON = "Runs Refresh Button";
    public static final String RUNS_USAGE_BUTTON = "Runs Usage Button";
    public static final String RUNS_GRID = "Runs Grid";

    // Settings View
    public static final String SETTINGS_TEXT_FIELD = "Settings Text Field";
    public static final String SETTINGS_TEXT_INPUT = "Settings Text Input";
    public static final String SETTINGS_SELECT = "Settings Select";
    public static final String SETTINGS_PASSWORD_INPUT = "Settings Password Input";
    public static final String SETTINGS_SAVE_BUTTON = "Settings Save Button";
    public static final String SETTINGS_TEST_JIRA_BUTTON = "Settings Test Jira Button";
    public static final String SETTINGS_JIRA_RESULT = "Settings Jira Result";
    public static final String SETTINGS_THEME_SWITCHER = "Settings Theme Switcher";
    public static final String SETTINGS_BUSY_SELECT = "Settings Busy Select";
    public static final String SETTINGS_BUSY_PREVIEW_BUTTON = "Settings Busy Preview Button";
    public static final String SETTINGS_AMBIENT_ENABLED = "Settings Ambient Enabled";
    public static final String SETTINGS_AMBIENT_MODE = "Settings Ambient Mode";
    public static final String SETTINGS_AMBIENT_MIN_INPUT = "Settings Ambient Min Input";
    public static final String SETTINGS_AMBIENT_MAX_INPUT = "Settings Ambient Max Input";
    public static final String SETTINGS_AMBIENT_QUIET_INPUT = "Settings Ambient Quiet Input";
    public static final String SETTINGS_AMBIENT_EFFORT = "Settings Ambient Effort";
    public static final String SETTINGS_AMBIENT_CONCURRENT_INPUT = "Settings Ambient Concurrent Input";
    public static final String SETTINGS_AUTOSLEEP_ENABLED = "Settings Autosleep Enabled";
    public static final String SETTINGS_AUTOSLEEP_THRESHOLD_FIELD = "Settings Autosleep Threshold Field";
    public static final String SETTINGS_AUTOSLEEP_THRESHOLD_INPUT = "Settings Autosleep Threshold Input";
    public static final String SETTINGS_AUTOSLEEP_SOFTCAP_FIELD = "Settings Autosleep SoftCap Field";
    public static final String SETTINGS_AUTOSLEEP_SOFTCAP_INPUT = "Settings Autosleep SoftCap Input";
    public static final String SETTINGS_PAUSE_STATUS = "Settings Pause Status";
    public static final String SETTINGS_PAUSE_REASON_INPUT = "Settings Pause Reason Input";
    public static final String SETTINGS_PAUSE_TOGGLE_BUTTON = "Settings Pause Toggle Button";
    public static final String SETTINGS_BACKOFF_ENABLED = "Settings Backoff Enabled";
    public static final String SETTINGS_BACKOFF_BASE_INPUT = "Settings Backoff Base Input";
    public static final String SETTINGS_BACKOFF_MULTIPLIER = "Settings Backoff Multiplier";
    public static final String SETTINGS_BACKOFF_MAX_INPUT = "Settings Backoff Max Input";
    public static final String SETTINGS_BACKOFF_RETRIES_INPUT = "Settings Backoff Retries Input";
    public static final String SETTINGS_BACKOFF_STATUS = "Settings Backoff Status";
    public static final String SETTINGS_BACKOFF_RESET_BUTTON = "Settings Backoff Reset Button";
    public static final String SETTINGS_RUN_SETUP_WIZARD_BUTTON = "Settings Run Setup Wizard Button";

    // Vaadin Grid Shadow Selectors
    public static final String GRID_HEADER_TR_CSS = "Grid Header Tr Css";
    public static final String GRID_TH_SLOT_CSS = "Grid Th Slot Css";
    public static final String GRID_BODY_ROWS_CSS = "Grid Body Rows Css";
    public static final String GRID_TD_SLOT_CSS = "Grid Td Slot Css";
}
