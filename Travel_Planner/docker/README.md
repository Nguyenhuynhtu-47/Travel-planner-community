# Backend production Docker

Chỉ triển khai Backend; MySQL nằm trên Raff, Nginx chạy trên host Ubuntu.
Cấu hình đã được kiểm tra tĩnh, chưa build image, chạy container hoặc kết nối production.
Các lệnh triển khai dưới đây dành cho người vận hành thực hiện sau khi duyệt cấu hình.

## Các file

```text
Travel_Planner/backend/Dockerfile
Travel_Planner/backend/.dockerignore
Travel_Planner/docker/compose.yaml
Travel_Planner/docker/.env.prod.example
Travel_Planner/docker/README.md
```

Build dùng Maven Wrapper của repository, JDK 22; runtime dùng JRE 22, UID/GID 10001.
Hai image Temurin `22-jdk-jammy` và `22-jre-jammy` được pin digest đã xác minh trên registry,
hỗ trợ linux/amd64 của EC2 t3.small. Java 22 đã hết hỗ trợ; cần lên kế hoạch nâng Java
và quét lỗ hổng image trước khi công khai. Không đổi Java/dependency trong bước này.
BuildKit cache `/root/.m2` lưu Maven dependencies và Wrapper distribution, không lưu secret.
Build bỏ qua cả biên dịch và thực thi test; CI vẫn chịu trách nhiệm kiểm thử.

Container giới hạn RAM 1280 MiB, RAM+swap 1536 MiB, CPU 1.5, 256 PID;
heap 128–640 MiB, metaspace tối đa 192 MiB, direct memory 64 MiB, code cache 96 MiB.
Đây là mức khởi đầu cho host RAM 2 GiB, chưa kiểm chứng tải thực tế. Theo dõi OOM,
độ trễ và dung lượng đĩa. Log JSON xoay 3 file × 10 MiB. Root filesystem chỉ đọc;
`/tmp` tmpfs 64 MiB cho Tomcat/upload/native libraries, có quyền thực thi cho Netty/gRPC.
Không có volume lưu media; ứng dụng sử dụng Cloudinary.

## Đường dẫn và cấu hình riêng

File thật hiện tại vẫn ở `D:/TLCN/Travel_Planner/.env.prod`; không cần chuyển file này.
Firebase JSON và truststore nằm ở `D:/TLCN/TravelPlannerSecrets/`.
Ba biến `TP_*` dưới đây chỉ chọn image và đường dẫn; không chứa password.
Compose không đọc `.env.prod` như `env_file`. File được mount chỉ đọc thành `/app/.env`,
được `spring.config.import` hiện có nạp khi chạy tại `/app`.

Nếu cần tạo cấu hình mới, dùng `.env.prod.example` làm mẫu rồi điền riêng ngoài Git.
Đây là Java properties: không thêm `export`, không bọc giá trị trong dấu nháy;
dùng `/` trong đường dẫn và lưu ý quy tắc escape của properties với ký tự `\`.
Không truyền file này vào Flutter build. Không dùng `docker compose config` in toàn bộ
cấu hình hoặc đưa password vào tham số lệnh/log.

Kiểm tra thủ công trước khi khởi chạy:

- `DB_URL` phải dùng đúng Raff hostname/port/database, `sslMode=VERIFY_IDENTITY`, không tự tạo database.
- Truststore URL trong container là `file:///run/secrets/raff-mysql-truststore.p12`,
  loại PKCS12; CA phù hợp hostname Raff và password truststore chính xác.
- `JWT_SECRET` ít nhất 32 byte UTF-8. `OTP_PEPPER` và `PASSWORD_RESET_PEPPER` phải riêng biệt,
  không rỗng/mặc định; đề nghị mỗi khóa từ 32 byte ngẫu nhiên mã hóa hex. Code hiện tại
  không áp độ dài tối thiểu cho hai pepper. Không đổi pepper tùy tiện khi còn OTP/token hợp lệ.
- Image truyền alias `--app.auth.otp.pepper=${auth.otp.pepper}` cho email-change:
  Spring giải placeholder sang OTP pepper đã cấu hình, không shell-expand và không đưa
  giá trị secret vào argv. Nếu chạy Java trực tiếp ngoài image, phải cấu hình riêng
  `app.auth.otp.pepper=${OTP_PEPPER}`; hai namespace trong source hiện chưa thống nhất.
- Profile prod, schema validate, bootstrap/seed false và Hikari 5/1 được ép bởi
  environment/CMD của image, tránh tạo schema hoặc seed khi chạy image này.
- Gmail SMTP 587, auth, STARTTLS enable/required; tài khoản và app password riêng.
  Source hiện mặc định `mail.smtp.ssl.trust=*`; cần rà soát trust và xác minh hostname
  trước khi công khai. STARTTLS riêng lẻ không chứng minh đã xác thực đầy đủ certificate.
- FCM enabled, đúng Firebase project/service account; Google client IDs phải khớp các ứng dụng
  nếu dùng Google login. Cloudinary và provider keys phải hợp lệ. TomTom chỉ cần key khi bật;
  kiểm tra LocationIQ/ORS quota và endpoint theo tài khoản. Không đưa secret Backend vào app.
- `ALLOWED_ORIGINS` là HTTPS origin thực tế của Web Admin, không có path hoặc dấu `/` cuối;
  bỏ localhost/wildcard trong production, để `ALLOWED_ORIGIN_PATTERNS` rỗng nếu không cần.
- Kiểm tra các tài khoản demo/admin đã seed: seed=false không vô hiệu hóa tài khoản cũ.
  Đổi mật khẩu mặc định hoặc xử lý qua quy trình quản trị đã duyệt trước khi công khai.
- `validate` chỉ chặn thay đổi schema. Khi start, scheduled jobs vẫn có thể cập nhật DB,
  phát thông báo Admin/FCM hoặc dọn media Cloudinary; rà soát dữ liệu đang chờ trước lần start đầu.

Hikari 5 kết nối phù hợp quota Raff 20 kết nối cho một instance, nhưng Workbench,
instance cũ và những client khác vẫn cùng dùng quota đó. Không chạy song song nhiều bản
Backend nếu chưa đánh giá pool, scheduled jobs và simple STOMP broker trong bộ nhớ.

## Windows: kiểm tra tĩnh, build và xuất image

Chạy PowerShell tại Git root. Dùng `--env-file NUL` để Compose không tự đọc `.env` local.
`config --quiet` chỉ kiểm tra Compose, không kiểm tra nội dung secret, DB hoặc quyền trong container.

```powershell
Set-Location D:/TLCN/Travel_Planner
$env:TP_BACKEND_IMAGE = 'travel-planner-backend:20261215-1'
$env:TP_ENV_FILE = 'D:/TLCN/Travel_Planner/.env.prod'
$env:TP_SECRET_DIR = 'D:/TLCN/TravelPlannerSecrets'
docker compose --env-file NUL -f Travel_Planner/docker/compose.yaml config --quiet
# Các lệnh sau mới thực hiện build; chưa được chạy trong bước chuẩn bị này.
docker compose --env-file NUL -f Travel_Planner/docker/compose.yaml build backend
docker image inspect $env:TP_BACKEND_IMAGE --format '{{.Os}}/{{.Architecture}}'
docker save --output D:/TLCN/travel-planner-backend-20261215-1.tar $env:TP_BACKEND_IMAGE
Get-FileHash D:/TLCN/travel-planner-backend-20261215-1.tar -Algorithm SHA256
```

Docker Desktop cần Linux containers/BuildKit; lần build đầu cần Internet để tải images,
APT và Maven. Chỉ build/export thì không mount secret và không chạy Backend.
Quét image bằng Trivy ở bước tiếp theo; Trivy filesystem trong CI không thay thế image scan.
Không dùng tag `latest`; giữ tag/digest bản đang chạy để rollback.

## Chuyển lên AWS sau khi duyệt

Tạo `/opt/travel-planner/secrets` trên server bằng SSH, không khởi chạy Backend ở bước này:

```bash
sudo install -d -o ubuntu -g ubuntu -m 0750 /opt/travel-planner
sudo install -d -o ubuntu -g ubuntu -m 0700 /opt/travel-planner/secrets
```

Từ PowerShell, thay `YOUR_EC2_HOST` bằng host thật, kiểm tra SSH host fingerprint:

```powershell
scp -i D:/TLCN/TravelPlannerSecrets/travel-planner-key.pem D:/TLCN/travel-planner-backend-20261215-1.tar ubuntu@YOUR_EC2_HOST:/opt/travel-planner/
scp -i D:/TLCN/TravelPlannerSecrets/travel-planner-key.pem Travel_Planner/docker/compose.yaml ubuntu@YOUR_EC2_HOST:/opt/travel-planner/
scp -i D:/TLCN/TravelPlannerSecrets/travel-planner-key.pem D:/TLCN/Travel_Planner/.env.prod D:/TLCN/TravelPlannerSecrets/travel-planner-fcm.json D:/TLCN/TravelPlannerSecrets/raff-mysql-truststore.p12 ubuntu@YOUR_EC2_HOST:/opt/travel-planner/secrets/
```

Đây là sao chép có chủ đích lên server, không di chuyển/xóa file Windows. SSH private key
chỉ dùng tại Windows, **không upload**. Không cần upload CA riêng nếu đã có trong PKCS12.
Đảm bảo disk đủ chỗ cho tar, image mới/cũ và Docker layers; không prune tùy tiện bản rollback.

Trên AWS (Docker cần quyền phù hợp, thêm `sudo` nếu tài khoản chưa có quyền):

```bash
cd /opt/travel-planner
sha256sum travel-planner-backend-20261215-1.tar
# So sánh với SHA256 ở Windows trước khi load.
docker load --input travel-planner-backend-20261215-1.tar
sudo chown 10001:10001 secrets/.env.prod secrets/travel-planner-fcm.json secrets/raff-mysql-truststore.p12
sudo chmod 0400 secrets/.env.prod secrets/travel-planner-fcm.json secrets/raff-mysql-truststore.p12
export TP_BACKEND_IMAGE=travel-planner-backend:20261215-1
export TP_ENV_FILE=/opt/travel-planner/secrets/.env.prod
export TP_SECRET_DIR=/opt/travel-planner/secrets
docker compose --env-file /dev/null -f compose.yaml config --quiet
# Preflight bằng shell, không chạy Backend/không kết nối DB:
docker compose --env-file /dev/null -f compose.yaml run --rm --no-deps --no-build --pull never --entrypoint /bin/sh backend -c 'test -r /app/.env && test -r /run/secrets/travel-planner-fcm.json && test -r /run/secrets/raff-mysql-truststore.p12'
```

Mount file riêng cho phép giữ thư mục host secrets mode 0700 trong khi UID container
đọc được các file 0400 thuộc UID 10001. Không chmod 777. Với Docker rootless/user namespace,
cần điều chỉnh ownership theo mapping thực tế và chạy lại preflight, không bỏ non-root.
Windows Docker Desktop có cơ chế ACL/share riêng; kiểm tra quyền file mount trước khi start.

## Khởi chạy, kiểm tra, dừng, cập nhật

**Chỉ chạy sau khi chủ hệ thống duyệt kết nối Raff và tác động scheduled jobs.**
Không cần checkout source/build trên AWS: `--no-build --pull never` bắt buộc dùng image đã load,
kể cả khi đường dẫn build context `../backend` không có trên server.

```bash
docker compose --env-file /dev/null -f compose.yaml up -d --no-build --pull never backend
docker compose --env-file /dev/null -f compose.yaml ps
docker compose --env-file /dev/null -f compose.yaml logs --tail 100 backend
docker inspect --format '{{.State.Health.Status}}' "$(docker compose --env-file /dev/null -f compose.yaml ps -q backend)"
curl --fail http://127.0.0.1:8080/api/health
docker stats --no-stream
# Dừng mà không xóa dữ liệu production:
docker compose --env-file /dev/null -f compose.yaml stop backend
```

Đọc log riêng, không công khai log nếu có thông tin tài khoản hoặc lỗi cấu hình nhạy cảm.
`/api/health` hiện chỉ trả trạng thái ứng dụng, không truy vấn DB/Firebase. Healthy không chứng minh
TLS MySQL, SMTP, FCM hoặc các provider hoạt động. Cần xác nhận log khởi tạo pool/validate
và các chức năng thật sau khi được phép; không mở endpoint diagnostics chứa secret.
Docker không tự restart chỉ vì healthcheck unhealthy; policy restart áp dụng khi process thoát.

Cập nhật: build tag mới trên Windows, save/SCP/checksum/load, ghi lại tag cũ;
đặt `TP_BACKEND_IMAGE` thành tag mới rồi chạy lại `up -d --no-build --pull never backend`.
Rollback: đặt tag cũ vẫn còn trên máy rồi chạy cùng lệnh. Đây là rollback image,
không hoàn tác dữ liệu đã thay đổi hoặc làm secret/config cũ tương thích tự động.
Mỗi phiên shell mới phải export lại ba biến `TP_*`; container đang chạy vẫn restart theo Docker.

## Nginx, proxy, HTTPS và CD sau này

Port 8080 chỉ bind loopback; Security Group không mở 8080 hoặc MySQL công khai.
Nginx trên host proxy tới `http://127.0.0.1:8080`, cấp TLS cho hostname API/Web Admin.
Giữ đường dẫn `/api/...` và WebSocket `/ws`; dùng HTTP/1.1, Upgrade/Connection và timeout
phù hợp. STOMP dùng `/app`, `/user`, `/queue`, không có endpoint `/ws-native` trong source hiện tại.
Nginx phải ghi đè `X-Forwarded-For` bằng `$remote_addr` khi là proxy biên duy nhất,
gửi `X-Real-IP`, Host và X-Forwarded-Proto đúng; không tin giá trị client tự gửi.

ClientIpResolver hiện nhận **IP chính xác, không nhận CIDR**. Compose tạo bridge gateway
`172.30.0.1` và tin IP này cùng loopback. Kiểm tra subnet không trùng mạng host/VPC/VPN;
nếu cần đổi thì export đồng thời `TP_BACKEND_SUBNET` và `TP_BACKEND_GATEWAY`.
Nếu Docker NAT thực tế cho IP peer khác, xác minh rồi đặt `TP_TRUSTED_PROXIES` thành
danh sách IP proxy chính xác; không tin toàn bộ Internet/subnet. Phải kiểm thử IP rate-limit
qua Nginx. Chưa cấu hình Spring forwarded-header processing mới trong bước này.

Chưa tạo Nginx config/certificate/CD workflow. Sau khi chạy thủ công được xác minh:
thêm cấu hình Nginx/HTTPS, kiểm tra CORS + WebSocket + IP forwarding + FCM trên điện thoại;
quét image, kiểm chứng RAM/disk và rollback. CD tương lai dùng image đã qua CI,
tag/digest bất biến, secret ngoài Git, bước phê duyệt và health gate; giữ nguyên CI hiện có.
