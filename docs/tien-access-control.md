# Phân quyền trong hệ thống quản lý thiết bị mượn

## Phạm vi và nguồn tham khảo (2024–2026)

Hai trường hợp dưới đây minh họa hai lớp kiểm tra khác nhau. Không có kết luận rằng dự án dùng các sản phẩm bị ảnh hưởng hoặc mang hai mã CVE này.

| CVE | Ngày công bố (UTC) | CVSS | CWE | Sản phẩm |
|---|---|---|---|---|
| [CVE-2025-14881](https://www.cve.org/CVERecord?id=CVE-2025-14881) | 19/12/2025 | 4.0, 3,8 (thấp, có chỉ số E:U) | CWE-639 | pretix |
| [CVE-2025-14082](https://www.cve.org/CVERecord?id=CVE-2025-14082) | 10/12/2025 | 3.1, 2,7 (thấp) | CWE-284 | Keycloak |

**pretix.** Theo [thông báo GHSA](https://github.com/advisories/GHSA-r2h2-g46h-8mx8), API xử lý tệp thiếu kiểm tra quyền đối với tệp được xác định bằng UUID. [Bản vá](https://github.com/pretix/pretix/commit/4b5651862c57c6e384822d1d23292342126c479a) gắn tệp với ngữ cảnh phiên khi tạo, kiểm tra lại ngữ cảnh khi đọc và trả lỗi chung nếu không khớp. Các dòng được sửa gồm 2025.8.3, 2025.9.3 và 2025.10.1. Trong hệ thống mượn thiết bị, ID chỉ xác định bản ghi. Quyền của nhân viên còn phụ thuộc vào quan hệ sở hữu.

**Keycloak.** [Thông báo GHSA](https://github.com/advisories/GHSA-6q37-7866-h27j) ghi nhận kiểm tra quyền chưa đầy đủ khi đọc siêu dữ liệu vai trò trong API quản trị, được khắc phục từ 26.5.0. [Commit liên kết](https://github.com/keycloak/keycloak/commit/89a8cddfd669178565ae50989c49216a945d1371) giới hạn việc chọn chính sách theo loại tài nguyên và phạm vi quyền khi truy vấn người dùng. Mô tả commit tập trung vào truy vấn người dùng nên không đủ căn cứ quy toàn bộ thay đổi của API vai trò cho riêng commit này. Bài học áp dụng là xác định quyền theo từng thao tác quản trị.

## [Before]

Nhánh `feat/tien-access-control-before` giữ nguyên mã nguồn tại `e8dd823e13081a3c6f72af60eda68a1a8b0c3721`. Đây là mốc đối chiếu mã nguồn. Chưa có request/response, log hoặc ảnh chứng minh truy cập trái quyền ở bản này.

## [After]

Nhánh `feat/tien-access-control` dùng Spring Method Security và truy vấn JPA. Danh tính lấy từ SecurityContext sau xác thực. Máy chủ tra người dùng theo tên trong principal rồi truyền thực thể User vào truy vấn. Khi không tìm thấy bản ghi trong phạm vi của người dùng, API giữ lỗi nghiệp vụ hiện có (HTTP 400) cho cả ID không tồn tại và ID ngoài phạm vi. Khi Method Security từ chối vai trò, handler trả HTTP 403.

| Nghiệp vụ | EMPLOYEE | ADMIN |
|---|---|---|
| Lịch sử | Xem lịch sử cá nhân theo người đang đăng nhập, kể cả báo lỗi | Xem danh sách tổng hợp |
| Thông báo | Xem, đếm và xóa thông báo của mình | Xem và xóa toàn bộ |
| Mượn | Tạo, xem và xóa yêu cầu thuộc mình | Xem toàn bộ và xử lý xóa hàng loạt theo điều kiện nghiệp vụ |
| Trả | Xem danh sách cá nhân, tạo yêu cầu từ lượt mượn thuộc mình đã được duyệt | Xem và xóa toàn bộ |
| Phê duyệt | Không có quyền quản trị | Xem, lọc và cập nhật |

Các quyền được cộng theo vai trò thực tế. TECHNICIAN đứng riêng không được cấp các quyền trong bảng. SecurityConfig kiểm tra các đường dẫn quản trị trong phạm vi trên. Các hàm phê duyệt vốn đã có kiểm tra ADMIN ở service. Bản sửa giữ các kiểm tra này và bổ sung lớp kiểm tra HTTP. Đường dẫn xóa một thông báo dùng biến đường dẫn tương ứng với tham số controller.

## Đối chiếu khi demo

Tại thư mục gốc, dùng `git diff feat/tien-access-control-before..feat/tien-access-control -- quan_ly_thiet_bi_muon/backend/src`. Tập trung vào điều kiện truy vấn của hai repository, thứ tự xét quyền trong ReturnDeviceService và các annotation PreAuthorize. Chạy `sh ./mvnw test` trong thư mục backend với cơ sở dữ liệu thử nghiệm riêng đã cấu hình. AccessControlTests tạo dữ liệu trong giao dịch tự rollback và mô phỏng principal ở tầng service. DeviceWorkflowTests dùng MockMvc với bộ lọc bảo mật của ứng dụng.

### Kết quả thực chạy trên Cloud

JDK 17, Maven Wrapper 3.9.11, MariaDB 11.4.5 với utf8mb4 và dialect MariaDB. Chưa kiểm tra trên máy chủ MySQL gốc. Connector/J có cảnh báo truy vấn metadata RESERVED. Hibernate vẫn khởi tạo schema và hoàn thành kiểm thử.

| Kiểm tra | Kết quả |
|---|---|
| Lịch sử cá nhân với hai người dùng giả lập | Chỉ trả bản ghi của principal |
| Xóa thông báo và yêu cầu mượn | Xóa được bản ghi của chủ sở hữu, giữ nguyên bản ghi thuộc người khác |
| Trả thiết bị | Từ chối yêu cầu ngoài phạm vi trước khi đọc phê duyệt |
| Method Security cho nhân viên | Từ chối đọc và cập nhật phê duyệt, đọc toàn bộ lịch sử, đọc và xóa toàn bộ lượt trả |
| MockMvc GET /api/admin/approval | EMPLOYEE nhận 403, ADMIN nhận 200 |
| GET /thietbi247/api/admin/device trực tiếp và qua Vite | Cả hai trả 200, status OK và cùng mảng data |

Bằng chứng dưới đây trích từ Maven Surefire và chỉ chứa thống kê. Kết quả ở tầng service không chứng minh mọi thao tác đều đã được chạy qua HTTP. Chưa kiểm thử thao tác xóa với dữ liệu có đủ liên kết khóa ngoại, tích hợp Gemini hoặc Cloudinary.

```text
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 29.64 s -- in com.thietbi247.backend.AccessControlTests
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.016 s -- in com.thietbi247.backend.BackendApplicationTests
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.718 s -- in com.thietbi247.backend.DeviceWorkflowTests
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```
