Welcome to your
workplace portal.
Manage attendance, working hours, leave requests and employee expenses from one place.




## Attendance location labels and event details

The Admin attendance report displays **Office**, **Remote**, **Location captured**, or **Location unavailable** instead of raw IP/device strings. Click either location chip to view the corresponding event's device, OS, browser, IP (admin audit detail), GPS coordinates, accuracy, and Google Maps link when coordinates were captured. Check-in and check-out capture independently. GPS is optional: if permission is declined or unavailable, attendance still proceeds and the report displays Location unavailable.

To enable Office/Remote classification, set the Vercel environment variables:

- `ATTENDANCE_OFFICE_LATITUDE` — office latitude
- `ATTENDANCE_OFFICE_LONGITUDE` — office longitude
- `ATTENDANCE_OFFICE_RADIUS_METERS` — optional geofence radius in meters (defaults to 150)

If office coordinates are not configured, captured GPS points are labeled **Location captured** rather than incorrectly classified. Deploy over HTTPS for browser GPS permissions.

## AWS EC2 / Docker deployment

Build the image from this project directory (the directory containing `pom.xml` and `Dockerfile`):

```bash
docker build -t company-attendance .
```

Run it with your MySQL connection details and a persistent Docker volume for expense uploads:

```bash
docker volume create attendance-uploads
docker run -d --name company-attendance --restart unless-stopped \
  -p 8888:8888 \
  -e SPRING_DATASOURCE_URL='jdbc:mysql://YOUR_MYSQL_HOST:3306/company_attendance?createDatabaseIfNotExist=true&serverTimezone=Asia/Kolkata' \
  -e SPRING_DATASOURCE_USERNAME='YOUR_DB_USER' \
  -e SPRING_DATASOURCE_PASSWORD='YOUR_DB_PASSWORD' \
  -e ATTENDANCE_OFFICE_LATITUDE='23.325587' \
  -e ATTENDANCE_OFFICE_LONGITUDE='85.301383' \
  -e ATTENDANCE_OFFICE_RADIUS_METERS='50' \
  -e ATTENDANCE_OFFICE_IPS='YOUR_OFFICE_PUBLIC_IP' \
  -e APP_UPLOAD_DIR='/app/uploads/expenses' \
  -v attendance-uploads:/app/uploads \
  company-attendance
```

Replace the database placeholders and `YOUR_OFFICE_PUBLIC_IP` before running. Do not commit database passwords to Git. `ATTENDANCE_OFFICE_IPS` accepts one or more exact public IP addresses separated by commas (no spaces are required). A check-in or check-out whose recorded client IP matches this list is labeled **Office**. Otherwise, the existing GPS geofence decides between **Office** and **Remote**; if GPS is unavailable, the event remains **Location unavailable**. Check-in and check-out are labeled independently.

The IP to configure is the public internet IP of the office network, not a device's private address such as `192.168.x.x`. If the application is behind Nginx or a load balancer, configure that trusted proxy to set/forward the real client IP correctly. Browser GPS requires HTTPS in normal browsers; use an HTTPS domain/reverse proxy for production GPS capture.

The Docker volume keeps expense uploads when the container is replaced. Back up the volume and database separately.
