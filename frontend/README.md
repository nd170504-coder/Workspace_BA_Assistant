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
Jira và phân tích AI hiện hiển thị “Sắp có”, chưa gọi API cho các chức năng này.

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
