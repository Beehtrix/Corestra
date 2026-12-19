# Flow settings (Thiết lập flow)

Mỗi flow Flowise và Manual Testing có một mục **⚙ Flow settings** ghim ở đầu danh sách step (trên
step 1). Badge cạnh tên là số rule dùng chung đang bật + số biến mặc định. Bấm mục này: trong Flowise
Flow settings mở thành drawer (bấm lại khi drawer đang ẩn thì hiện lại đúng drawer đó) với các trang **Shared rules**, **Default variables**, **Target**,
**Aggregation** và **Flow** (bật/tắt flow, Organizer log). Mục này không kéo thả, không xoá được.

## Trang "Shared rules"

**Inject rule dùng chung** — áp cho mọi step, chạy **trước** rule riêng của step.

- Step có rule riêng (đang bật) cùng **target + selector** thì rule của step thắng, rule chung bị
  bỏ qua ở step đó (tên header so sánh không phân biệt hoa thường).
- Ví dụ: header `User-Agent: MyApp/5.2` cho cả flow; `Authorization: Bearer {{auth.accessToken}}`
  cho mọi step trừ step login.
- Target mới **REQUEST_REMOVE_HEADER**: xoá mọi header có tên trong Selector (vd. `If-None-Match`,
  `Accept-Encoding`). Không cần giá trị. Không dùng được cho session binding.

**Extract rule dùng chung** — chạy trên response của mọi step, **sau** extractor riêng của step.
Step có extractor (đang bật) ghi cùng tên biến thì extractor của step thắng. Vd. lấy CSRF mới nhất
từ cookie `XSRF-TOKEN` sau mỗi request.

Thao tác (chuột phải trên bảng):

| Mục | Tác dụng |
| --- | --- |
| Add / Edit (double-click, Enter) | Mở editor rule như ở step |
| Exclude steps… | Danh sách step có checkbox: bỏ chọn = step đó bỏ qua rule. Cột *Skips steps* hiện các step bị bỏ qua |
| Copy rule(s) to clipboard / Paste rules | Dùng chung clipboard rule với bảng rule của step (Ctrl+Alt+C / Ctrl+V) |
| Duplicate, Remove (Delete), Clear all | Như các bảng khác |

Cột **On** bật/tắt rule. Tab **Rules** của từng step liệt kê rule chung đang áp cho step đó dưới
**⚙ From flow settings** (chữ nghiêng, pill `flow`; bị gạch và ghi `overridden` khi rule của step thay
thế nó). Double-click dòng đó mở Flow settings.

## Trang "Target"

Đổi nơi kết nối, header Host và SNI cho các step khớp host, xem [Target rules](TARGET_RULES.md).

## Trang "Default variables"

Bảng `key = value`, sửa trực tiếp trong ô, là giá trị ban đầu của mỗi lần chạy. Thứ tự ưu tiên:

`biến mặc định < Run Context / biến của lane Manual Testing (khác rỗng) < giá trị extract trong lần chạy`

Dùng được trong rule (`{{device}}`) và trong template Manual Testing. Key trống bị bỏ; key trùng
giữ giá trị đầu tiên.

## Trang "Aggregation" (Flowise)

Khi flow chạy qua Auto Trigger, response live được ghép thêm response của các step được tick:
chọn **Mode**, **Final step** (hoặc step được trigger) và biến cần lấy. Mục **Steps in the aggregation**
liệt kê mọi step, mỗi step một ô tick (`n · METHOD · tên`, kèm dòng "k of N steps included"), nên chọn
đúng response của step nào được gộp. Ô này cũng chính là ô *Include this step's response in the live
response* trong view **Trigger** của step (thanh icon). Không có final step = tắt aggregation.

## Áp dụng ở đâu

Mọi đường chạy flow đều dùng chung một hàm gộp (`FlowStepEffective`), nên hành vi giống nhau:
Run / Run step của Flowise, Manual Testing, flow con được trigger, flow login/keep-alive của Auth
Provider, Auto Trigger (prerequisite, request live, downstream), Access Flow Target, scenario setup,
teardown. Kiểm tra biến thiếu (Run Context, Auto Trigger input, Auth Provider) cũng tính rule chung
và coi biến mặc định là có sẵn.

Manual Testing: request bỏ chọn **Apply inject rules for this request** cũng bỏ qua inject rule
chung của request đó.

## Lưu trữ và export

Lưu trong flow (`rules`: `sharedInjectRules`, `sharedExtractRules`, `excludedSteps`,
`defaultVariables`); project cũ vẫn mở bình thường. Export đã làm sạch che giá trị literal của
inject rule chung và giá trị biến mặc định như giá trị của step; placeholder như
`{{credentials.password}}` được giữ nguyên.
