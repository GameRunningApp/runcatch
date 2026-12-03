"""메일 발송. Gmail SMTP + 앱 비밀번호 (표준 라이브러리 smtplib만 사용)."""
import smtplib
from email.message import EmailMessage

from config import SMTP_PASSWORD, SMTP_USER


def send_mail(to: str, subject: str, body: str):
    message = EmailMessage()
    message["From"] = SMTP_USER
    message["To"] = to
    message["Subject"] = subject
    message.set_content(body)
    with smtplib.SMTP_SSL("smtp.gmail.com", 465, timeout=10) as smtp:
        smtp.login(SMTP_USER, SMTP_PASSWORD)
        smtp.send_message(message)
