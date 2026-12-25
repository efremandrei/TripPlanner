# Trip Planner 3.0 · Android build 21

## Finding and saving trips

Sign in with the same Google account on the web and Android. Trips lists owned online trips even if you skip the initial download. Choose **Download & open** for one trip or **Bulk download, import & manage** for the multi-select picker. New trips default to phone and server when linked. Turn **Also save to Tripper** off to keep a new trip on the phone.

## Inviting travelers

Open **Share**, enter a Gmail address and choose read only or read and write. **Invite & share** saves the invitation before opening Android's share sheet. The recipient must sign into the invited account and choose **Inbox → Accept & download**. Joining from the website also enrolls the trip in Android sync. The organizer can manage access from **Travelers**. Old anonymous join links no longer grant access.

## Planning

Open a trip for its overview, upcoming stop and categories. In Itinerary, drag a handle to swap scheduled time slots in the same day or tap the calendar to move a stop. Moving a hotel or transport start time shifts the end by the same interval. Review fixed bookings before changing their schedule.

## Sync and recovery

Foreground refresh runs roughly every 20 seconds. Android schedules deferred retries when connected. Offline saves use the latest local snapshot for each trip. An upload based on a stale revision stops for review. Use **Resolve** and choose the phone or server copy. Export a copy from Manage before discarding edits you want to retain. Removing server access prevents further downloads and updates. Offline copies already on a device can remain there.

## Server

Tripper 0.4.0 adds the account catalog, individual trip downloads, idempotent creates, decline and permission updates. Keep the existing tripplanner_data volume when recreating the QNAP application. Android falls back to the full list on older services. New permission controls and decline require the upgraded service.
