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

Chủ dự án báo cáo đã triển khai thủ công Backend/Web/APK, HTTPS và Nginx thành công.
Các thao tác đó không được thực hiện hoặc kiểm chứng lại trong phiên chuẩn bị CD này.
Cấu hình CD dưới đây đã được viết, chưa chạy deployment thực tế; CI hiện có được giữ nguyên.
`docker/.gitattributes` giữ LF cho shell scripts khi checkout trên Windows hoặc Linux.

## CD: kiến trúc và gate

Workflow duy nhất: `.github/workflows/cd-pipeline.yml` (`CD`). Không thay thế CI.

| Job | Trách nhiệm |
|---|---|
| prepare | Xác minh repository, workflow CI, event push main, SHA và đủ 5 job success; chọn component theo baseline riêng |
| backend | Build amd64, Trivy image blocking, push GHCR, SSH pull digest, Compose/health/rollback |
| web | Build production, checksum, upload staging, đổi symlink atomic, HTTPS smoke/rollback |
| mobile | Build APK nội bộ; chỉ manual `release` mới được xuất bản APK ký ổn định lên GitHub Releases |
| summary | Hiển thị success/failure/skipped của từng component; không che lỗi upstream |

`workflow_run` chỉ nhận CI hoàn tất thành công từ push `main` của đúng repository.
Script kiểm tra lại qua GitHub REST API, bao gồm workflow ID/path, head repository,
head SHA, latest run attempt và đúng năm job không bị skipped:
`Java static analysis`, `Backend tests, coverage and JAR`,
`Flutter web analyze, test and build`, `Flutter mobile analyze, test and build`,
`Secrets and HIGH/CRITICAL vulnerabilities`. Đây là tên check trong source;
chưa có quyền xác minh Ruleset/required checks thực tế. Không đổi các tên này hoặc CI.

Source build checkout đúng SHA đã qua CI. Script điều khiển lấy từ commit workflow
đã nằm trong lịch sử main, không lấy script deploy cũ theo SHA rollback.
Không download/thực thi artifact từ PR. Push develop/feature/PR/CI fail không deploy.
Workflow phải được merge vào main/default branch trước khi `workflow_run` hoạt động;
khuyến nghị default branch là main. Dispatch chỉ chấp nhận workflow ref main.

Gate tự động chỉ nhận SHA hiện tại của main. Vì vậy CI cũ hoàn tất muộn sẽ bị từ chối;
chờ CI của main mới nhất. Concurrency toàn workflow không hủy deployment đang chạy,
GitHub chỉ giữ một pending run; `flock` trên EC2 khóa thêm Backend/Web và thao tác thủ công.
Server từ chối CD run number nhỏ hơn marker của bản đã triển khai.
Trước khi gọi script cập nhật, runner kiểm tra còn ít nhất khoảng 35 phút trong job
để chứa timeout SSH script và thời gian rollback, tránh bắt đầu deploy sát job timeout.
Không tự hủy job trong lúc cập nhật; nếu bị mất runner/kill máy thì người vận hành phải
đối chiếu container, symlink và marker trước khi retry. Không có bảo đảm rollback khi mất điện/SIGKILL.

Baseline được lưu qua GitHub Deployments API: environment `production`, task riêng
`cd-backend`, `cd-web`, `cd-mobile`, payload `travel-planner-cd-v1`, status success.
Chỉ advance sau khi delivery thành công; artifact Mobile nội bộ cũng là một delivery.
`required_contexts=[]` khi tạo record chỉ tránh để API record thực hiện một gate khác;
gate CI riêng ở prepare vẫn bắt buộc đủ đúng năm job success cho SHA đã chọn.
Không dùng record tự sinh của Environment để tính baseline. Backend/Web có marker phụ
ở `/opt/travel-planner/state/` và bản cấu hình/image trước đó trong releases.
Nếu baseline thiếu, không truy xuất được lịch sử hợp lệ, hoặc không là ancestor của target,
build lại component an toàn. API lỗi thì fail, không tự bỏ gate.

Đường dẫn Backend, Web, Mobile kích hoạt component tương ứng. Compose chỉ kích hoạt Backend;
deploy/transport scripts kích hoạt Backend và Web. Workflow/security gate/control script
là shared configuration, kích hoạt cả ba. README/docs thuần không trigger component khi đã có baseline;
lần chạy đầu chưa có baseline sẽ build cả ba. GitHub Variables đổi không có Git diff,
phải dùng `force_backend`, `force_web`, `force_mobile` tương ứng.

## GitHub Environment, Variables và Secrets

Tạo Environment **production**, giới hạn branch main và bật reviewer nếu repository/plan hỗ trợ.
Không sửa Ruleset/Branch Protection để chạy CD. Cấu hình dưới đây do chủ dự án tự thực hiện.
Các Actions dùng nguyên full SHA đã pin trong CI hiện tại; không thêm action SSH bên thứ ba.

| Loại | Tên | Giá trị/cách sử dụng |
|---|---|---|
| Variable | EC2_HOST | `44.220.139.15` hoặc hostname EC2 thực tế |
| Variable | EC2_USER | `ubuntu` |
| Variable | API_BASE_URL | `https://travel-planner-community.duckdns.org` không có `/api` hoặc `/` cuối |
| Variable | CARTO_API_KEY | Client map key có restriction/quota phù hợp |
| Variable | GOOGLE_SERVER_CLIENT_ID | Google OAuth Web/server client ID dùng cho Mobile |
| Secret | EC2_SSH_KEY | Private deployment key riêng, không dùng lại key cá nhân nếu có thể |
| Secret | EC2_KNOWN_HOSTS | Dòng known_hosts đã đối chiếu fingerprint qua kênh tin cậy |
| Secret | ANDROID_KEYSTORE_BASE64 | Base64 một dòng của keystore ổn định do chủ sở hữu chọn |
| Secret | ANDROID_KEYSTORE_PASSWORD | Password keystore |
| Secret | ANDROID_KEY_ALIAS | Alias ổn định |
| Secret | ANDROID_KEY_PASSWORD | Password key |
| Variable | ANDROID_SIGNING_CERT_SHA256 | SHA-256 certificate đã duyệt, hex có/không dấu `:` |
| Variable | MOBILE_RELEASE_SIGNING_VERIFIED | Chỉ đặt `true` sau khi xác minh key/Google/Firebase và cài thử |
| Variable | ANDROID_MIN_VERSION_CODE | VersionCode lớn nhất đã phân phối ngoài các Releases do CD quản lý; APK chính thức phải lớn hơn |

Các client define là dữ liệu đọc được trong JS/APK; dùng Variables không biến chúng thành secret.
Web hiện chưa dùng Google sign-in/server client ID và chưa có STOMP client; define được truyền
theo cấu hình triển khai chung nhưng không thêm chức năng mới. Mobile dùng Google server client ID.
CD yêu cầu cả hai client key/ID đã điền để không xuất bản bản build thiếu cấu hình bản đồ/đăng nhập.
Không đưa DB password, JWT/OTP peppers, Firebase Admin JSON, truststore hoặc `.env.prod` lên GitHub.
Các file đó tiếp tục ở EC2, không được đọc/copy/thay đổi bởi pipeline.

`GITHUB_TOKEN` tự cấp, job build Backend có `packages:write`, job ghi Deployment có
`deployments:write`, prepare có `actions:read`. Chỉ job Mobile có `contents:write` để tạo
Release được yêu cầu thủ công. Token không được lưu trên EC2. Environment reviewer cần xem
cả SHA và operation trước khi duyệt, đặc biệt rollback/release.

## Deployment SSH key và host verification

Windows PowerShell, tự chạy khi sẵn sàng (các lệnh này chưa được thực thi):

```powershell
ssh-keygen -t ed25519 -f D:/TLCN/TravelPlannerSecrets/travel-planner-deploy -C travel-planner-github-cd
```

Chọn key riêng không passphrase cho automation; giới hạn quyền đọc private key bằng Windows ACL.
Đưa nội dung private key vào Environment Secret EC2_SSH_KEY qua GitHub UI, không in vào log.
Public `.pub` được thêm vào `/home/ubuntu/.ssh/authorized_keys` trên AWS bằng phiên quản trị
hiện có. Có thể đặt prefix `restrict ` cho public key (SSH exec/SCP SFTP vẫn dùng được,
nhưng không forwarding/PTY). `.ssh` mode 0700, authorized_keys mode 0600, đúng owner ubuntu.
User thuộc Docker group có quyền tương đương root; giới hạn quyền truy cập key/GitHub là bắt buộc.
Nếu muốn user ít quyền hơn, cần thiết kế wrapper quản trị riêng; chưa mở rộng phạm vi này.

Trong phiên quản trị hiện có đăng nhập đúng user ubuntu, thêm public key mà không ghi đè key cũ:

```bash
install -d -m 0700 "$HOME/.ssh"
touch "$HOME/.ssh/authorized_keys"
chmod 0600 "$HOME/.ssh/authorized_keys"
# Thay phần public key bằng nội dung file .pub mới, KHÔNG dùng private key.
printf '%s\n' 'restrict ssh-ed25519 YOUR_NEW_PUBLIC_KEY travel-planner-github-cd' >> "$HOME/.ssh/authorized_keys"
```

Trên EC2 qua console/phiên tin cậy, xem public host key và fingerprint:

```bash
sudo ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub -E sha256
sudo cat /etc/ssh/ssh_host_ed25519_key.pub
```

Tạo EC2_KNOWN_HOSTS theo dạng `EC2_HOST ssh-ed25519 <public-host-key>` đúng host Variable.
Nếu lấy bằng `ssh-keyscan` từ Windows/Git Bash, phải đối chiếu fingerprint qua console trước;
không tự tin kết quả keyscan. Pipeline dùng StrictHostKeyChecking=yes, không tự quét host key.
Security Group cần cho runner kết nối SSH; IP GitHub-hosted runners thay đổi. Chủ hệ thống
phải chọn chính sách mạng phù hợp, không tự mở SSH/8080/MySQL toàn Internet trong CD.

## GHCR và quyền pull trên EC2

Image: `ghcr.io/nguyenhuynhtu-47/travel-planner-community-backend:<full-commit-sha>`.
Runner scan local image trước khi push; server nhận `image@sha256:...`, không dùng latest.
Tag SHA là nhãn truy vết; digest mới là định danh triển khai bất biến. Rebuild cùng SHA
có thể khác do APT/Maven; digest đã scan của đúng lần chạy được truyền cho EC2.
Giữ package private nếu đang private, không tự đổi visibility. Cho repository quyền publish
package bằng GITHUB_TOKEN trong package Actions access settings nếu cần.

Nếu package public thì pull anonymous. Nếu private, chủ sở hữu tạo credential **read:packages**
tối thiểu (PAT classic theo hỗ trợ GHCR hiện tại, không cấp repo/write/delete rộng tùy tiện),
rồi đăng nhập một lần dưới đúng user ubuntu trên EC2 bằng `docker login ghcr.io --password-stdin`.
Không đặt PAT này trong workflow hoặc `.env.prod`; cấu hình Docker credential helper nếu có.
Không lưu token trong shell history hoặc tham số command. Quản lý expiry/rotation riêng.
Không tự đăng nhập Docker bằng sudo nếu pipeline chạy dưới user ubuntu.

Ví dụ nhập credential read-only trực tiếp trên EC2, không ghi token vào command history:

```bash
read -r -p 'GHCR read username: ' tp_ghcr_user
read -r -s -p 'GHCR read-only token: ' tp_ghcr_token
printf '\n'
printf '%s' "$tp_ghcr_token" | docker login ghcr.io --username "$tp_ghcr_user" --password-stdin
unset tp_ghcr_token tp_ghcr_user
```

Trivy image giữ HIGH/CRITICAL blocking kể cả unfixed. Java 22/Jammy/dependencies cũ có thể
bị gate mới chặn dù `trivy fs` CI xanh. Đây là lỗi cần cập nhật image/dependency có kiểm chứng,
không thêm exception/ignore hoặc đổi severity để bỏ qua. Chưa scan image trong phiên viết CD.

## Bootstrap EC2 một lần, do chủ hệ thống thực hiện

Không thay Nginx root/config, certificate hoặc production secret. Trước tiên sao lưu site hiện tại,
ghi lại image/container/Compose đang chạy và xác nhận dung lượng trống, Docker quyền ubuntu,
Python3/curl/tar/flock/timeout, Compose V2 có `config --format json` và quyền đọc file secrets UID10001.
Backend cần đang chạy tên `travel-planner-backend-1`; deployment đầu từ chối nếu không có bản cũ để rollback.

Sao chép **chỉ** `docker/scripts/bootstrap-web.sh` sang AWS bằng SSH quản trị đã có.
Chạy thủ công trong maintenance window ngắn:

```powershell
# Từ Git root; dùng key quản trị hiện có để bootstrap, không upload private key.
scp -i D:/TLCN/TravelPlannerSecrets/travel-planner-key.pem Travel_Planner/docker/scripts/bootstrap-web.sh ubuntu@44.220.139.15:/home/ubuntu/bootstrap-web.sh
```

```bash
sudo bash /home/ubuntu/bootstrap-web.sh ubuntu
```

Script giữ nguyên site cũ tại `/opt/travel-planner/releases/web/bootstrap-<UTC time>` và tạo:

```text
/var/www/travel-planner-web -> /opt/travel-planner/web-current
/opt/travel-planner/web-current -> /opt/travel-planner/releases/web/<release>
/opt/travel-planner/incoming/        # upload có checksum
/opt/travel-planner/state/           # marker từng component
/opt/travel-planner/releases/backend/ # compose/image cũ cho rollback
/opt/travel-planner/secrets/          # giữ nguyên, không thay owner/quyền/nội dung
```

Chuyển đổi directory -> symlink lần đầu có cửa sổ gián đoạn ngắn; các lần CD sau đổi
`web-current` bằng rename atomic trong cùng filesystem. Nginx cần cho phép follow symlinks;
kiểm tra quyền traverse `/opt`, `/opt/travel-planner`, `releases`, `web` cho www-data.
Bootstrap tạo các directory public 0755 và upload/state 0750, không mở secrets.
Nếu site cũ dùng quyền nhóm đặc biệt, hãy duyệt quyền trước khi chạy bootstrap.
Bootstrap có trap khôi phục site cũ nếu lỗi; không chạy lại khi đã là symlink.
Không cần cấp quyền ghi `/var/www` cho ubuntu hoặc sửa Nginx cho mỗi lần deploy.

Nếu deployment thủ công dùng subnet/gateway/trusted proxies khác mặc định, chủ sở hữu
tạo `/opt/travel-planner/network.env` chỉ chứa các dòng `TP_BACKEND_SUBNET=...`,
`TP_BACKEND_GATEWAY=...`, `TP_TRUSTED_PROXIES=...` đã xác minh. Không đặt secret hoặc
shell expression ở đây; script đọc dữ liệu, không source file. Nếu giữ mặc định thì không tạo.
CD giữ nguyên resource limits Compose hiện tại. Không mount thêm hoặc thay production env.

## Backend/Web: health và rollback

Backend pull digest trước khi dừng bản cũ, lưu Compose cũ và gắn rollback tag riêng vào
image ID đang chạy. Apply Compose đã qua CI bằng `--no-build --pull never`, validate
prod/schema/seed/bootstrap/non-root/read-only/loopback invariants, chờ Docker healthy
tối đa 300 giây rồi kiểm tra JSON status UP cả loopback và HTTPS. Thất bại sẽ phục hồi
Compose và image trước đó rồi health lại; job vẫn báo fail kể cả rollback thành công.
Có downtime ngắn do single container, không blue/green để tránh tăng RAM/quota DB.
Health hiện không chứng minh DB/FCM/SMTP/chi tiết nghiệp vụ; JVM startup/JPA validate
và smoke endpoint chỉ cung cấp mức bảo đảm giới hạn.

Web kiểm tra checksum, chỉ giải nén regular files/directories an toàn vào release mới,
kiểm tra index/main JS/bootstrap, đổi symlink atomic, kiểm tra HTTPS và marker SHA của
bản vừa build; checksum nội dung index/bootstrap/main JS từ HTTPS phải trùng file local
để phát hiện cả trường hợp Nginx trả HTML fallback thay cho JS. Rollback về symlink trước nếu smoke lỗi. Bản bootstrap cũ chỉ có HTTP
smoke vì chưa có marker SHA. Client đang mở trang/bộ nhớ cache/service worker cũ có thể
cần reload; atomic filesystem switch không bảo đảm tương thích mọi request đang bay.
Không thay cache header/Nginx trong bước này; cần xác minh không cache index/marker lỗi thời.

Giữ current và hai release thành công gần nhất, thêm immediate rollback target nếu cần.
Chỉ xóa directory CD quản lý/đã delivered, không xóa bootstrap. Chỉ thử bỏ đúng image
reference cũ đã ghi trong ledger, không force và giữ image reference rollback còn cần.
Image còn dùng sẽ được giữ và báo để operator xem xét. Upload/release thất bại được giữ
để điều tra; theo dõi disk 20 GB, dọn các thư mục thất bại theo run ID sau khi đối chiếu.
Không chạy docker system prune, không chạm volumes/secrets/database. Sau khi chuyển CD,
đừng dùng lệnh manual cũ chọn nhầm image: lấy digest hiện hành từ release ledger.

## Android release signing và phiên bản

Source hiện giữ `applicationId=com.example.mobile`, version `1.0.0+1`, AGP9.1.0,
Kotlin2.4.0, Gradle9.3.1. CD dùng Java17, Flutter3.47.7, Android36/build-tools36.0.0,
NDK28.2.13676358 giống CI. Backend vẫn Java22/Maven Wrapper hiện có.
Gradle chỉ dùng production signing khi đủ bốn giá trị; thiếu một phần thì fail.
Không có key thì CI/bản CD nội bộ tiếp tục debug signing, tên APK có `internal-debug`;
không coi đây là chữ ký production. Không tự tạo hoặc thay key trong pipeline.
Debug keystore trên runner có thể thay đổi giữa các lần chạy; bản nội bộ debug không
được bảo đảm cập nhật đè APK trước đó. Cấu hình stable key để kiểm thử luồng cập nhật thật.

Chọn keystore ổn định do chủ dự án kiểm soát, backup ngoại tuyến và bảo vệ password.
Nếu đã có key phát hành thì dùng lại, không tạo key mới. Nếu chưa có, chủ sở hữu tự quyết
định việc tạo key theo Flutter Android release guide; không tạo tự động trong nhiệm vụ này.
Windows có thể tạo Base64 file riêng để nhập Secret qua UI:

```powershell
# Thay bằng keystore đã được chủ sở hữu duyệt; không dùng file này làm source Git.
$keyFile = 'D:/TLCN/TravelPlannerSecrets/owner-approved-release.jks'
[IO.File]::WriteAllText('D:/TLCN/TravelPlannerSecrets/android-keystore.base64', [Convert]::ToBase64String([IO.File]::ReadAllBytes($keyFile)))
keytool -list -v -keystore $keyFile
```

Đối chiếu certificate SHA-1/SHA-256, đăng ký trên Firebase/Google OAuth Android client
cho đúng package, kiểm tra Google Sign-In/FCM trên APK ký thật. Google server client ID
là OAuth Web client ID, không phải Android client ID hoặc Firebase Admin credential.
Chủ dự án tự cập nhật Firebase/Google nếu cần; CD không thay google-services.json.
APK debug đã phân phối và APK release key mới không cập nhật đè được nhau: có thể phải
gỡ bản cũ (mất dữ liệu local). Không đổi application ID để né chữ ký.

Official release yêu cầu đủ secrets, MOBILE_RELEASE_SIGNING_VERIFIED=true và đúng
certificate SHA256. Script kiểm tra thực tế bằng apksigner, application ID/version qua
aapt; versionCode phải tăng so với Releases có marker và ANDROID_MIN_VERSION_CODE
do chủ sở hữu cung cấp cho các bản đã phân phối bên ngoài CD. Trước khi phát hành bản tiếp
theo, tăng `version: x.y.z+N` trong pubspec, merge main và đợi CI xanh của chính SHA đó.
Tạo tag `vX.Y.Z` trỏ SHA đã duyệt; workflow không tự tạo tag hoặc ghi đè Release có sẵn.
Artifact APK/checksum giữ 14 ngày; trong repository public, người có quyền đọc Actions
có thể tải artifact, vì vậy “nội bộ” là kênh artifact, không phải cam kết bí mật APK.

## Chạy CD lần đầu, redeploy, rollback và phát hành

1. Review/merge thay đổi vào main qua CI; workflow chưa có trên main thì không tự chạy CD.
2. Cấu hình Environment/Variables/Secrets và GHCR read access trên EC2.
3. Owner bootstrap symlink Web, xác minh site cũ vẫn HTTPS UP; lưu image/Compose cũ.
4. Đợi CI từ push main thành công đủ 5 job. Lần đầu CD có thể cần approve production.
5. Theo dõi prepare: đúng SHA/CI run, baseline unknown sẽ build cả ba.
6. Xem Trivy image trước khi deploy. Nếu gate chặn thì production cũ không bị thay đổi.
7. Kiểm tra Backend/Web deployment record, marker, symlink, health, disk/RAM và APK artifact.
8. Thử rollback có kiểm soát trong thời điểm được duyệt; không tuyên bố CD hoạt động trước bước này.

GitHub UI: Actions -> CD -> Run workflow -> branch **main** -> commit SHA đầy đủ:

- `operation=deploy`: SHA phải là main HEAD có main-push CI thành công; chọn force component
  khi redeploy cùng commit hoặc đổi Variables. Không bật force nếu chỉ muốn dùng change detection.
- `operation=rollback`: SHA cũ vẫn phải nằm trong main và có main-push CI thành công;
  chọn rõ force_backend và/hoặc force_web. Pipeline rebuild/rescan bản cũ; nếu gate mới
  chặn thì không hạ bảo mật để rollback. Mobile không downgrade APK bằng thao tác này.
- `operation=release`: cung cấp release_tag `vX.Y.Z` đã tồn tại đúng SHA, chỉ build Mobile;
  yêu cầu signing/version verification. Backend/Web không được deploy theo thao tác release.

Windows Git Bash/PowerShell nếu đã có GitHub CLI đăng nhập (không bắt buộc cài mới):

```powershell
# Dùng SHA main đã được duyệt, không tự lấy HEAD của branch feature.
gh workflow run cd-pipeline.yml --ref main -f commit=FULL_APPROVED_MAIN_SHA -f operation=deploy -F force_web=true
# Sau khi tăng version, merge và CI xanh; tự tạo tag tại đúng SHA đã duyệt:
git tag v1.0.1 FULL_APPROVED_MAIN_SHA
git push origin v1.0.1
gh workflow run cd-pipeline.yml --ref main -f commit=FULL_APPROVED_MAIN_SHA -f operation=release -f release_tag=v1.0.1
```

Tag push riêng không trigger CD; manual release luôn kiểm tra tag/CI. Không tạo public
Release nếu signing chưa được cấu hình/xác minh. Release đã tồn tại, kể cả draft, sẽ fail
thay vì ghi đè; workflow tạo draft và chỉ publish sau khi upload đủ assets thành công.
Nếu upload API lỗi sau khi tạo một phần, giữ draft để owner kiểm tra và xử lý thủ công.

GitHub Actions logs: prepare hiển thị component/baseline; Backend có Trivy artifact;
summary có trạng thái từng job; Deployments API ghi commit, artifact và CI/CD run.
Không chia sẻ log chứa thông tin nhạy cảm. Nếu server đã cập nhật nhưng GitHub record
thất bại, production có thể vẫn tốt; marker server là bằng chứng bổ sung, baseline cũ
sẽ khiến lần sau rebuild an toàn. Không tự sửa baseline để che một deployment fail.

## Giới hạn và việc chưa kiểm chứng

Chỉ kiểm tra tĩnh trong phiên triển khai code CD: chưa SSH AWS, chưa build/push GHCR,
chưa chạy scan image/deploy/sign APK/tạo Release. Cần xác minh plan GitHub hỗ trợ approval,
quyền package/token, security group cho SSH, trust host key, disk/RAM, quyền symlink/Nginx,
credential GHCR, certificate Android/Google và actual main CI. Không thay Ruleset tự động.
Manifest Android hiện còn usesCleartextTraffic=true và application ID mẫu; chưa sửa vì
ngoài phạm vi signing/CD. Java22 hết hỗ trợ và SMTP wildcard trust là rủi ro đã ghi nhận riêng.

Build lại chỉ component thay đổi tiết kiệm runner minutes, cache dùng version/key như CI;
image scan tải DB trên runner, artifact retention 14 ngày và GHCR images vẫn tốn storage.
Không thêm dịch vụ AWS/trả phí; theo dõi hạn mức GitHub Actions/GHCR và traffic EC2/Raff.
Không có bảo đảm zero downtime hoặc rollback database; schema/seed/migration không chạy.

Nguồn tham khảo chính thức:
[workflow_run và security](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflow_run),
[Deployments API](https://docs.github.com/en/rest/deployments/deployments),
[GHCR authentication](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry),
[Flutter Android signing](https://docs.flutter.dev/deployment/android).
