# Bài làm Applied AI

Họ tên: Hoàng Đình Tùng
Mã sinh viên:
Lớp: HCM-KS24-CNTT1
Repository: https://github.com/HOANGDINHTUNG/HCM_KS24_CNTT1_DANHGIANANGLUC_APPLIED_AI
Công cụ AI đã dùng (ví dụ ChatGPT, Gemini, Claude, Copilot): Gemini

## 1. Nhật ký dùng AI (Mục 4.4 – tối thiểu 5 dòng, mỗi dòng đủ 4 cột)

| # | Bạn hỏi / giao việc gì cho AI | AI trả lời / sinh ra gì (tóm tắt) | Bạn giữ, sửa hay bỏ – vì sao | Bạn kiểm chứng bằng cách nào (lệnh, test, kết quả) |
|---|---|---|---|---|
| 1 | Giải thích luồng xử lý GET /api/books?keyword= và tìm nguyên nhân lỗi B1 không tìm được theo tên sách không phân biệt hoa thường và theo tác giả | Chỉ ra BookRepository.search chỉ dùng LIKE trên b.title và chưa hạ chữ thường cho title/author/keyword | Giữ hướng sửa thêm điều kiện lower(b.author) và lower(b.title) trong JPQL để xử lý ngay tại truy vấn DB | Viết test searchBookByTitleAndAuthorCaseInsensitive trong BugFixTest, chạy `.\gradlew.bat test` đạt |
| 2 | Kiểm tra logic tính hạn trả trong LoanService.borrow gây lỗi B2 hạn trả bị cộng thành nhiều tháng | Phát hiện dòng 39 dùng today.plusWeeks(LOAN_DAYS) với LOAN_DAYS = 14 nên thành 14 tuần thay vì 14 ngày | Giữ cách sửa đổi plusWeeks thành plusDays(LOAN_DAYS) | Viết test borrowSetsDueDate14DaysFromToday trong BugFixTest, chạy `.\gradlew.bat test` kiểm tra dueDate = hôm nay + 14 ngày |
| 3 | Kiểm tra logic trả sách trong LoanService.returnBook gây lỗi B3 số bản còn giảm thay vì tăng | Phát hiện dòng 51 trừ availableCopies đi 1 thay vì cộng thêm 1 khi trả sách | Giữ cách sửa đổi - 1 thành + 1 trong returnBook | Viết test returnBookIncreasesAvailableCopies trong BugFixTest, chạy `.\gradlew.bat test` xác nhận availableCopies tăng từ 3 lên 4 |
| 4 | Thiết kế endpoint gia hạn POST /api/loans/{id}/renew theo đúng thứ tự kiểm tra lỗi và giới hạn 2 lần | Sinh khung LoanService.renew kiểm tra lần lượt không tồn tại, đã trả, quá hạn, renewCount >= 2 rồi cộng 7 ngày | Giữ logic, bổ sung kiểm tra null cho renewCount và giữ nguyên ranh giới hạn trả đúng hôm nay vẫn được gia hạn | Viết 2 test trong LoanFeatureTest (gia hạn đủ 2 lần, chặn lần 3, hạn hôm nay, 404, ALREADY_RETURNED, OVERDUE), chạy `.\gradlew.bat test` đạt |
| 5 | Thiết kế GET /api/readers/{email}/loans?status= tính status, overdueDays và lateFee | Gợi ý tạo ReaderLoanResponse và lọc status trong stream sau khi lấy danh sách từ LoanRepository | Sửa câu query thêm join fetch book để tránh lỗi LAZY khi open-in-view=false và chuẩn hoá email/status không phân biệt hoa thường | Viết 2 test trong LoanFeatureTest (sắp xếp dueDate, tính phí 5000đ/ngày, trả sớm = 0, status lạ 400, mảng rỗng), chạy `.\gradlew.bat test` đạt |

## 2. Lỗi đã sửa (Mục 4.1)

| Lỗi | Nguyên nhân (tệp, dòng) | Cách sửa | Test chứng minh |
|---|---|---|---|
| B1 | `BookRepository.java`, dòng 13-14: query JPQL chỉ lọc `b.title like concat('%', :kw, '%')`, thiếu tìm theo `b.author` và chưa chuyển chữ thường | Sửa query thành `lower(b.title) like lower(concat('%', :kw, '%')) or lower(b.author) like lower(concat('%', :kw, '%'))` | `BugFixTest.searchBookByTitleAndAuthorCaseInsensitive` |
| B2 | `LoanService.java`, dòng 39: gọi `today.plusWeeks(LOAN_DAYS)` với `LOAN_DAYS = 14` nên cộng 14 tuần | Đổi thành `today.plusDays(LOAN_DAYS)` để cộng đúng 14 ngày | `BugFixTest.borrowSetsDueDate14DaysFromToday` |
| B3 | `LoanService.java`, dòng 51: `returnBook` gán `book.getAvailableCopies() - 1` làm giảm số bản còn khi trả | Đổi thành `book.getAvailableCopies() + 1` | `BugFixTest.returnBookIncreasesAvailableCopies` |

## 3. Tính năng AI POST /api/ai/recommendations (Mục 4.3)

### Prompt hệ thống bạn dùng (dán nguyên văn)

### Bạn xử lý thế nào khi mô hình trả sai định dạng, bịa dữ liệu, hoặc dịch vụ lỗi

### Một lần AI (trợ lý lập trình) gợi ý sai và bạn phát hiện ra
