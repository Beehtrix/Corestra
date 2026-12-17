# Làm việc với giao diện Corestra

Hướng dẫn ngắn về các thành phần giao diện dùng chung ở mọi tab.

## Command palette

**Ctrl+Alt+K** (đổi được trong Project > Hotkeys) mở ô tìm kiếm ở giữa phía trên tab Corestra.
Gõ vài chữ để:

- chuyển tới một tab, flow, Auth/Session profile hay trang cài đặt;
- chạy nhanh: Run flow, Run Auth Now, Validate Access project, Toggle details, Open Log.

Enter / → để mở, Esc để đóng. Phím tắt chỉ có hiệu lực khi tab Corestra đang hiện.

## Drawer (panel trượt)

Auth Provider, Auth Profile, **⚙ Flow settings** của Flowise và các trình sửa trong Access Testing
mở thành panel đè lên bên phải tab thay vì dialog:

- Đóng drawer (Close hoặc Esc) là **lưu**; **Ctrl+S** lưu ngay mà không đóng.
- Bản ghi chưa hợp lệ (ví dụ Flow Contract còn lỗi) sẽ hỏi **Discard and close** hoặc
  **Keep editing**.
- Menu bên trái là các mục; huy hiệu cạnh mục cho biết số lỗi/số rule.
- Chuyển sang tab gốc khác thì drawer tạm ẩn, quay lại vẫn còn.

## Vùng chi tiết (Flowise, Manual Testing)

- **⤢** phóng to vùng tab Rules/Target/… ; **▾** thu gọn (Ctrl+Alt+D); double-click tên tab cũng
  phóng to.
- Nút **«** ở đầu danh sách step thu sidebar thành dải hẹp.
- Request template trong Flowise chỉ xem: step mới lấy từ capture, **+ Add step → Paste raw
  request…** hoặc **From Proxy history…**.

## Bảng trống, menu, thông báo

- Bảng trống hiện gợi ý và nút làm ngay (ví dụ **+ Add extract rule**, **Auto extract**); chuột
  phải vẫn mở menu đầy đủ.
- Menu chuột phải nhóm theo màu: tạo (xanh dương), sửa, clipboard (tím), chạy (xanh lá), gợi ý
  (vàng), xóa (đỏ).
- Thông báo ngắn (Saved, Copied…) hiện ở góc dưới phải và tự ẩn.
- Dialog giữ kích thước bạn kéo; lần mở sau nhớ lại kích thước đó.

## Watch console

Tab Watch → **Console**: **Snapshot baseline** lưu lần probe hiện tại, **Check now** (F5) probe
lại, **Poll** 5 s / 30 s / 1 min. So sánh **vs baseline**, **vs previous** hoặc **pick 2** điểm trên
timeline (Ctrl+click điểm thứ hai). Bảng Observed keys hiện Baseline / Now / Δ / Expect / Result;
khung diff (JSON/Raw) liệt kê mọi path đổi, **Watch this JSON path** biến một dòng diff thành
observation. Probe dùng lại header của request sống gần nhất mà Watch thấy.
