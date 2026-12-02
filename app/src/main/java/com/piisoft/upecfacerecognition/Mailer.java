package com.piisoft.upecfacerecognition;

import java.io.File;
import java.util.Date;
import java.util.Properties;

import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeBodyPart;
import javax.mail.internet.MimeMessage;
import javax.mail.internet.MimeMultipart;

/** Sends a plain-text email through the user's own SMTP account. */
public final class Mailer {
    private Mailer() { }

    public static void send(Prefs p, String to, String subject, String body, File attachment) throws Exception {
        send(p.host(), p.port(), p.security(), p.user(), p.password(), to, subject, body, attachment);
    }

    public static void send(String host, int port, String security, String user, String password,
                            String to, String subject, String body) throws Exception {
        send(host, port, security, user, password, to, subject, body, null);
    }

    public static void send(String host, int port, String security, String user, String password,
                            String to, String subject, String body, File attachment) throws Exception {
        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(port));
        props.put("mail.smtp.auth", password == null || password.isEmpty() ? "false" : "true");
        props.put("mail.smtp.connectiontimeout", "20000");
        props.put("mail.smtp.timeout", "30000");
        props.put("mail.smtp.writetimeout", "30000");
        if (Prefs.SEC_SSL.equals(security)) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.ssl.checkserveridentity", "true");
        } else if (Prefs.SEC_STARTTLS.equals(security)) {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
            props.put("mail.smtp.ssl.checkserveridentity", "true");
        }
        Session session = Session.getInstance(props, new Authenticator() {
            @Override protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(user, password);
            }
        });
        MimeMessage m = new MimeMessage(session);
        m.setFrom(new InternetAddress(user.contains("@") ? user : user + "@" + host));
        m.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to));
        m.setSubject(subject, "UTF-8");
        if (attachment == null) m.setText(body, "UTF-8");
        else {
            MimeBodyPart text = new MimeBodyPart();
            text.setText(body, "UTF-8");
            MimeBodyPart file = new MimeBodyPart();
            file.attachFile(attachment, "image/jpeg", null);
            MimeMultipart mp = new MimeMultipart();
            mp.addBodyPart(text); mp.addBodyPart(file);
            m.setContent(mp);
        }
        m.setSentDate(new Date());
        Transport.send(m);
    }
}
