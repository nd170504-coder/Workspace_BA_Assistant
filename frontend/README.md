# Workspace BA Assistant — Frontend

React + TypeScript + Vite. Frontend gọi Spring Boot cho toàn bộ luồng auth,
không gọi Supabase Auth trực tiếp.

## Chạy local

1. Mở backend bằng Run Configuration IntelliJ đã nạp backend/.env.
2. Backend chạy ở http://localhost:8080.
3. Trong frontend, sao chép .env.example thành .env nếu chưa có.
4. Chạy:

```powershell
npm install
npm run dev
```

Mở http://localhost:5173/login. Vite giữ cổng 5173 (strictPort) để khớp CORS và
redirect URL đã khai báo với Supabase. Dùng hostname localhost nhất quán cho FE/BE.

## Các trang

- /login: đăng nhập bằng email và mật khẩu.
- /register: đăng ký và hướng dẫn xác nhận email.
- /auth/callback: nhận kết quả xác nhận, xóa fragment/query khỏi URL, dẫn về login.
- /profile: trang hồ sơ được bảo vệ; gọi GET /api/users/me.
- /workspaces: danh sách Workspace, tìm kiếm và tạo Workspace mới.
- /workspaces/:id: chi tiết, quyền truy cập và chỉnh sửa dành cho OWNER/ADMIN.
- /: chuyển tới Workspace hoặc đăng nhập tùy trạng thái phiên.

## Workspace

Sau đăng nhập, ứng dụng mở `/workspaces`. Giao diện dùng API backend thật:
`GET/POST /api/workspaces` và `GET/PATCH /api/workspaces/{id}`.
Tên tối đa 150 ký tự, mô tả tối đa 10.000 ký tự; xóa mô tả bằng chuỗi rỗng.
Danh sách chỉ hiển thị Workspace đã tham gia. MEMBER chỉ xem; OWNER/ADMIN
có thể chỉnh sửa. Quyền luôn được backend kiểm tra lại.

API Workspace gửi bearer token từ bộ nhớ; khi bị 401, ứng dụng refresh phiên
và thử lại một lần. Có trạng thái tải, danh sách trống, không tìm thấy, lỗi và thử lại.
Hộp thoại hỗ trợ bàn phím và giữ nội dung nhập khi lưu thất bại.
## Kết nối Jira

Mở chi tiết Workspace để kết nối Jira. OWNER/ADMIN nhập site URL, email Atlassian,
API token và chọn “Token thường” hoặc “Token có scopes”. Form dùng
`PUT /api/workspaces/{id}/jira-connection`; backend xác nhận thông tin trước khi lưu.
Site đã liên kết được giữ cố định khi kết nối lại; email và token không được điền sẵn.
Token nhập chỉ nằm trong bộ nhớ form, không ghi localStorage/sessionStorage và được
xóa khỏi form khi kết nối thành công hoặc đóng hộp thoại.

Trạng thái lưu được đọc qua `GET .../jira-connection`. Khi đã kết nối, thành viên
có thể xem danh sách Jira Space có phân trang qua `GET .../jira-connection/spaces`.
Danh sách dùng quyền tài khoản Jira đã kết nối, không dùng tài khoản riêng của mỗi
thành viên. Mốc xác nhận hiển thị là thời gian backend đã lưu, không phải kiểm tra
live của riêng endpoint trạng thái.

OWNER/ADMIN có thể thay thông tin xác thực hoặc ngắt kết nối bằng
`DELETE .../jira-connection`. Lỗi token Jira cần kết nối lại không làm mất phiên
đăng nhập BA Assistant. Lỗi mạng, thiếu scopes, danh sách trống và lỗi cấu hình
máy chủ có thông báo riêng. Request gọi Jira có timeout 45 giây để chờ các bước
kiểm tra phía backend.

Chuẩn bị BE theo [JIRA_SETUP.md](../backend/JIRA_SETUP.md), bao gồm khóa mã hóa trong
`.env`. Không đặt token Jira hoặc khóa mã hóa vào biến `VITE_*`.
## Chọn Space và đồng bộ ticket

Trong chi tiết Workspace, OWNER/ADMIN tick các Space muốn đồng bộ rồi bấm
**Lưu lựa chọn**. Lựa chọn giữ nguyên qua các trang Jira, tối đa 20 Space; thao tác
lưu gửi toàn bộ danh sách numeric Jira IDs đến `PUT .../jira-projects/selection`.
Giao diện khóa lựa chọn nếu chưa tải được danh sách đã lưu để tránh ghi đè nhầm.

Bấm **Đồng bộ Space đã chọn** để gọi `POST .../jira-projects/sync`. Chỉ đồng bộ
lựa chọn đã lưu; thay đổi chưa lưu phải được lưu hoặc hủy trước. Request chờ tối
đa 120 giây vì backend thực hiện đồng bộ ngay trong request. Nút thao tác bị khóa khi
đang xử lý để tránh gửi trùng. Kết quả HTTP 200 vẫn có thể là PARTIAL_FAILURE hoặc
FAILED; giao diện đọc trạng thái tổng và từng Space, hiển thị số ticket đọc được,
tạo mới, cập nhật hoặc lỗi tương ứng.

**Space đã lưu** dùng `GET .../jira-projects`, gồm cả Space tạm dừng và số ticket
đã lưu. Bỏ tick rồi lưu sẽ ngừng đồng bộ, giữ lại ticket. **Xem ticket** gọi
`GET .../jira-projects/{localProjectId}/issues` với UUID nội bộ, có phân trang và
mô tả mở rộng từng ticket. MEMBER chỉ đọc dữ liệu. Ticket đã lưu vẫn xem được
khi Jira bị ngắt hoặc token cần kết nối lại.

Chi tiết giới hạn và hành vi dữ liệu phía BE: [JIRA_PROJECTS_API.md](../backend/JIRA_PROJECTS_API.md).
Phân tích AI là bước tiếp theo.

## Cấu trúc

- src/api: kiểu dữ liệu, fetch client, CSRF và hàng đợi thao tác phiên.
- src/auth: AuthProvider, context/hook và xử lý callback.
- src/components: thành phần giao diện dùng chung, bảo vệ route.
- src/pages: các trang auth và hồ sơ.
- e2e: test trình duyệt, mock backend.

## Luồng auth

Trước mỗi POST auth, client lấy CSRF token từ GET /api/auth/csrf.
Fetch dùng credentials: include để browser gửi cookie HttpOnly; người dùng không
phải copy token như trong Swagger.

Access token chỉ nằm trong bộ nhớ React, không ghi localStorage/sessionStorage.
Refresh token do backend đặt trong cookie HttpOnly. Khi tải lại trang, AuthProvider
gọi refresh để khôi phục phiên. Nếu gọi hồ sơ bị 401, frontend refresh rồi thử lại
một lần. Chưa có cơ chế định kỳ refresh khi tab để yên.

Các thao tác login/refresh/logout được xếp hàng trong cùng tab để tránh refresh
ghi lại cookie sau logout. Cơ chế này không khóa các tab trình duyệt khác.
Trạng thái pending và lỗi được hiển thị bằng tiếng Việt.
Lỗi máy chủ khi khôi phục phiên được phân biệt với phiên đã hết hạn.

Nếu Supabase không xác nhận được logout từ xa, frontend vẫn xóa access token
trong bộ nhớ và hiển thị thông báo. Access token đã cấp có thể còn hợp lệ đến
khi hết hạn theo chính sách backend.

Callback email không dùng token ở URL để tạo phiên ứng dụng. Sau xác nhận,
đăng nhập qua backend như bình thường.

## Biến môi trường

```dotenv
VITE_API_BASE_URL=http://localhost:8080
```

Chỉ chứa URL công khai. Không đặt database password, Supabase admin key hay
refresh token vào biến VITE_ vì chúng được đưa vào mã frontend.
.env được bỏ qua bởi Git; .env.example có thể commit.

## Kiểm tra

```powershell
npm run build
npm run lint
npm run test:e2e
```

Playwright dùng Chrome cài trên máy, chạy server test riêng cổng 5174 và mock API.
Không cần backend/Supabase hoạt động và không gửi email hay tạo tài khoản thật.
Server dev 5173 hiện tại không bị dừng.
Test kiểm tra đăng ký, lỗi đăng nhập, khôi phục phiên, refresh, logout đồng thời,
callback và bố cục mobile.
