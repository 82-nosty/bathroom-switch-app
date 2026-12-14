import SwiftUI

@main
struct BathroomSwitchApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}

struct SwitchStatus: Codable {
    let light: Bool
    let virtual: Bool
    let check: Bool
    let alarm: Bool
    let setup: Bool
    let angleOn: Int
    let angleOff: Int
    let port: Int
    let ip: String
    let rssi: Int
}

struct ContentView: View {
    @AppStorage("serverUrl") private var serverUrl = "http://bathroom.local:18088"
    @AppStorage("apiToken") private var apiToken = ""
    @State private var draftUrl = ""
    @State private var draftToken = ""
    @State private var savedBanner = ""
    @State private var status: SwitchStatus?
    @State private var errorMsg = ""
    private let timer = Timer.publish(every: 2.0, on: .main, in: .common).autoconnect()

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 16) {
                    statusBanner
                    controlButtons
                    if let s = status {
                        optionsCard(s)
                        if s.setup { setupCard(s) }
                    }
                    serverConfigCard
                    if !errorMsg.isEmpty {
                        Text(errorMsg).font(.caption).foregroundColor(.red)
                    }
                }
                .padding()
            }
            .navigationTitle("화장실 스위치")
            .onAppear {
                draftUrl = serverUrl
                draftToken = apiToken
                fetchStatus()
            }
            .onReceive(timer) { _ in fetchStatus() }
        }
    }

    private var statusBanner: some View {
        let text: String
        let bg: Color
        if let s = status {
            if s.setup {
                text = "설정 모드 (일반 제어 OFF)"
                bg = .yellow
            } else if s.alarm {
                text = "전환 실패 알람!"
                bg = .red
            } else {
                text = (s.light ? "켜짐 (ON)" : "꺼짐 (OFF)") + " | LV:" + (s.virtual ? "ON" : "OFF")
                bg = s.light ? .green : .gray
            }
        } else {
            text = "연결 대기 중..."
            bg = .gray.opacity(0.4)
        }
        return Text(text)
            .font(.title3.bold())
            .frame(maxWidth: .infinity)
            .padding()
            .background(bg.opacity(0.85))
            .foregroundColor(.black)
            .cornerRadius(12)
    }

    private var controlButtons: some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                Button("불 켜기 (ON)") { send("/api/on") }
                    .buttonStyle(ActionStyle(color: .blue))
                    .disabled(status?.setup == true)
                Button("불 끄기 (OFF)") { send("/api/off") }
                    .buttonStyle(ActionStyle(color: .pink))
                    .disabled(status?.setup == true)
            }
            Button("토글 (TOGGLE)") { send("/api/toggle") }
                .buttonStyle(ActionStyle(color: .orange))
                .disabled(status?.setup == true)
            if status?.alarm == true {
                Button("경고음 취소") { send("/api/cancel") }
                    .buttonStyle(ActionStyle(color: .red))
            }
        }
    }

    private func optionsCard(_ s: SwitchStatus) -> some View {
        VStack(spacing: 10) {
            HStack {
                Text("상태 체크 & 10초 알람")
                Spacer()
                Button(s.check ? "사용 중 (TC)" : "꺼짐 (FC)") {
                    send("/api/config?check=" + (s.check ? "0" : "1"))
                }
                .padding(.horizontal, 10).padding(.vertical, 6)
                .background(s.check ? Color.green : Color.gray)
                .foregroundColor(.black).cornerRadius(8)
            }
            HStack {
                Text("각도 설정 모드")
                Spacer()
                Button(s.setup ? "설정 중 (종료)" : "진입하기") {
                    send("/api/setup?mode=" + (s.setup ? "0" : "1"))
                }
                .padding(.horizontal, 10).padding(.vertical, 6)
                .background(s.setup ? Color.yellow : Color.gray)
                .foregroundColor(.black).cornerRadius(8)
            }
        }
        .padding()
        .background(Color(.secondarySystemBackground))
        .cornerRadius(12)
    }

    private func setupCard(_ s: SwitchStatus) -> some View {
        VStack(spacing: 10) {
            Text("서보 각도 조절").font(.headline)
            angleRow(title: "ON", val: s.angleOn) { delta in
                let next = max(0, min(180, s.angleOn + delta))
                send("/api/config?angleOn=\(next)&test=on")
            }
            angleRow(title: "OFF", val: s.angleOff) { delta in
                let next = max(0, min(180, s.angleOff + delta))
                send("/api/config?angleOff=\(next)&test=off")
            }
        }
        .padding()
        .background(Color(.secondarySystemBackground))
        .cornerRadius(12)
    }

    private func angleRow(title: String, val: Int, onStep: @escaping (Int) -> Void) -> some View {
        HStack {
            Text(title).frame(width: 40, alignment: .leading)
            ForEach([-5, -1, 1, 5], id: \.self) { d in
                Button(d > 0 ? "+\(d)" : "\(d)") { onStep(d) }
                    .padding(8).background(Color.gray.opacity(0.3)).cornerRadius(6)
            }
            Spacer()
            Text("\(val)°").bold()
        }
    }

    private var serverConfigCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("서버 연결 설정").font(.headline)
            TextField("http://IP:18088", text: $draftUrl)
                .textFieldStyle(.roundedBorder)
                .autocapitalization(.none)
                .disableAutocorrection(true)
            SecureField("API 토큰 (선택)", text: $draftToken)
                .textFieldStyle(.roundedBorder)
            Button("서버 주소/토큰 저장 및 연결") {
                serverUrl = draftUrl.trimmingCharacters(in: .whitespacesAndNewlines)
                apiToken = draftToken.trimmingCharacters(in: .whitespacesAndNewlines)
                savedBanner = "저장됨! 연결 시도 중..."
                UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
                fetchStatus()
            }
            .buttonStyle(ActionStyle(color: .blue))
            if !savedBanner.isEmpty {
                Text(savedBanner).font(.caption).foregroundColor(.green)
            }
        }
        .padding()
        .background(Color(.secondarySystemBackground))
        .cornerRadius(12)
    }

    private func fetchStatus() { send("/api/status") }

    private func send(_ path: String) {
        let base = serverUrl.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        guard let url = URL(string: base + path) else { return }
        var req = URLRequest(url: url)
        req.timeoutInterval = 6
        req.setValue("BathroomSwitchApp-v1", forHTTPHeaderField: "X-App-Client")
        if !apiToken.isEmpty { req.setValue(apiToken, forHTTPHeaderField: "X-Token") }
        URLSession.shared.dataTask(with: req) { data, _, err in
            DispatchQueue.main.async {
                if let err = err { errorMsg = err.localizedDescription; return }
                guard let data = data, let decoded = try? JSONDecoder().decode(SwitchStatus.self, from: data) else {
                    errorMsg = "응답 파싱 실패"; return
                }
                errorMsg = ""
                status = decoded
            }
        }.resume()
    }
}

struct ActionStyle: ButtonStyle {
    let color: Color
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .frame(maxWidth: .infinity)
            .padding()
            .background(color.opacity(configuration.isPressed ? 0.6 : 1.0))
            .foregroundColor(.black)
            .cornerRadius(10)
    }
}

