import SwiftUI
import UserNotifications

/// Opt in once. Notification content never names a condition. A delivered alert
/// alone plays no session. The person explicitly taps it to begin.
final class PromptDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = PromptDelegate()
    static let identifier = "cove.daily"
    func userNotificationCenter(_ center: UNUserNotificationCenter,
                                willPresent notification: UNNotification,
                                withCompletionHandler completion: @escaping (UNNotificationPresentationOptions) -> Void) {
        completion([.banner])
    }
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completion: @escaping () -> Void) {
        Task { @MainActor in
            if response.notification.request.identifier == Self.identifier,
               response.actionIdentifier == UNNotificationDefaultActionIdentifier { Session.shared.start() }
            completion()
        }
    }
}

struct ReminderView: View {
    @State private var time = Date()
    @State private var scheduled: Date?
    @State private var issue = ""
    @State private var waiting = false
    private let center = UNUserNotificationCenter.current()
    var body: some View {
        VStack(alignment:.leading,spacing:10) {
            Divider()
            DatePicker("Daily reminder",selection:$time,displayedComponents:.hourAndMinute).font(.headline)
            Text("A quiet notification offers a session. Tap it to start.").foregroundStyle(Color.mist)
            if let scheduled {
                Text("Set for \(scheduled.formatted(date:.omitted,time:.shortened))").foregroundStyle(Color.glow)
            }
            HStack {
                Button(scheduled == nil ? "Set reminder" : "Update time") {
                    waiting = true
                    Task { await schedule() }
                }.disabled(waiting)
                if scheduled != nil {
                    Spacer()
                    Button("Remove") {
                        center.removePendingNotificationRequests(withIdentifiers:[PromptDelegate.identifier])
                        center.removeDeliveredNotifications(withIdentifiers:[PromptDelegate.identifier])
                        scheduled = nil; issue = ""
                    }.disabled(waiting)
                }
            }.font(.headline).foregroundStyle(Color.glow).frame(minHeight:44)
            if !issue.isEmpty { Text(issue).foregroundStyle(Color.mist) }
        }.task {
            let requests = await center.pendingNotificationRequests()
            if let request = requests.first(where: { $0.identifier == PromptDelegate.identifier }),
               let trigger = request.trigger as? UNCalendarNotificationTrigger,
               let next = trigger.nextTriggerDate() {
                scheduled = next; time = next
            }
        }
    }
    @MainActor private func schedule() async {
        defer { waiting = false }
        do {
            guard try await center.requestAuthorization(options:[.alert]) else {
                issue = "Allow notifications for Cove in Settings to set a reminder."; return
            }
            let content = UNMutableNotificationContent()
            content.title = "Take a moment?"
            content.body = "Tap to start your Cove session."
            let date = Calendar.current.dateComponents([.hour,.minute],from:time)
            let trigger = UNCalendarNotificationTrigger(dateMatching:date,repeats:true)
            try await center.add(UNNotificationRequest(identifier:PromptDelegate.identifier,content:content,trigger:trigger))
            scheduled = time; issue = ""
        } catch { issue = "Couldn’t save this reminder. Try again." }
    }
}
