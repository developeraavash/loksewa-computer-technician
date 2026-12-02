#!/usr/bin/env python3
"""
Uploads all 14 official PSC Syllabus Units and the full LokSewa MCQ Question Bank
from app/src/main/assets/questions.json directly into your Supabase project via PostgREST.

Usage:
  SUPABASE_URL="https://<project-ref>.supabase.co" \
  SUPABASE_SERVICE_ROLE_KEY="<service-role-key>" \
  python3 supabase/upload_to_supabase.py
"""
import json
import os
import sys
import urllib.request

UNITS = [
    ("P1_GA", "Paper I · Part I (A)", "General Awareness (सामान्य ज्ञान)", 10, "1.1 Geography · 1.2 History/Culture · 1.3 Economy · 1.7 Constitution · 1.8 UN & SAARC/BIMSTEC", "https://psc.gov.np/", 1),
    ("P1_PM", "Paper I · Part I (B)", "Public Management (सार्वजनिक व्यवस्थापन)", 10, "2.1 Office Procedure · 2.2 Civil Service Act · 2.5 Budget · 2.8 Public Charter", "https://psc.gov.np/", 2),
    ("U1", "Part II · Unit 1", "Computer Fundamentals", 3, "1.1 Types · 1.2 Hardware/Software · 1.3 ASCII & Unicode · 1.4 Semiconductors & ICs", "https://www.sanfoundry.com/1000-computer-fundamentals-questions-answers/", 3),
    ("U2", "Part II · Unit 2", "Hardware Maintenance and Troubleshooting", 3, "2.1 BIOS, Motherboard, CRT/LCD/LED, BNC/RJ45/HDMI/DVI, UPS · 2.2 Troubleshooting · 2.3 Backup", "https://www.sanfoundry.com/computer-hardware-questions-answers/", 4),
    ("U3", "Part II · Unit 3", "Operating System", 2, "3.1 OS Types · 3.4 Windows & Unix · 3.6 Disks/Partitions · 3.7 Users & Permissions · 3.10 Server OS", "https://www.sanfoundry.com/operating-system-questions-answers/", 5),
    ("U4", "Part II · Unit 4", "Networking", 2, "4.1 Topologies · 4.4 OSI Model · 4.5 TCP/UDP Ports · 4.6 Switch/Router/Firewall · 4.9 IP/Subnet/DNS/DHCP", "https://www.sanfoundry.com/computer-network-questions-answers/", 6),
    ("U5", "Part II · Unit 5", "Computer Architecture", 2, "5.1 Sequential Circuits, Von Neumann/Harvard, RISC/CISC · 5.4 Addressing Modes · 5.5 DMA · 5.6 Memory", "https://www.sanfoundry.com/computer-organization-questions-answers/", 7),
    ("U6", "Part II · Unit 6", "Database Management System", 2, "6.1 DBMS · 6.2 Normalization · 6.3 Keys/Indexing · 6.6 SQL · 6.8 MySQL & PostgreSQL", "https://www.sanfoundry.com/1000-database-management-system-questions-answers/", 8),
    ("U7", "Part II · Unit 7", "Application Package (Word, Excel, PowerPoint)", 3, "7.1 Word & Mail Merge · 7.2 Excel Formulas & Refs · 7.3 PowerPoint", "https://www.sanfoundry.com/ms-office-mcqs/", 9),
    ("U8", "Part II · Unit 8", "Programming Concept and Data Structure", 2, "8.1 OOP · 8.2 Flowchart · 8.3 C/C++/Java · 8.6 Linked List/Stack/Queue · 8.7 Recursion · 8.8 Sorting", "https://www.sanfoundry.com/1000-data-structure-questions-answers/", 10),
    ("U9", "Part II · Unit 9", "Web Technology, Social Media and Video Conference", 2, "9.1 CMS · 9.2–9.3 HTML · 9.4 CSS & RSS · 9.5 Web/Proxy Server · 9.6 Social Media · 9.7 Video Conf", "https://www.sanfoundry.com/1000-html-questions-answers/", 11),
    ("U10", "Part II · Unit 10", "Cyber Security", 3, "10.2 Phishing/DDoS/Malware · 10.3 IAM · 10.4 Firewall/IDS/IPS · 10.5 Crypto/Digital Signature · 10.8 ISO 27001", "https://www.sanfoundry.com/cyber-security-questions-answers/", 12),
    ("U11", "Part II · Unit 11", "Software Engineering", 2, "11.1 SDLC · 11.2 Project Mgmt · 11.3 SRS · 11.4 Design · 11.5 Testing · 11.6 Maintenance", "https://www.sanfoundry.com/software-engineering-questions-answers/", 13),
    ("U12", "Part II · Unit 12", "Relevant Legislations and Institutions", 4, "12.1 ICT Policy 2072 · 12.2 ETA 2063 · 12.3 ITERT 2075 · 12.4 Govt Website Directive 2078 · 12.5 MoCIT/DoIT/NITC/SOC", "https://mocit.gov.np/", 14),
]


def post_upsert(base_url: str, key: str, table_query: str, rows: list):
    url = f"{base_url.rstrip('/')}/rest/v1/{table_query}"
    data = json.dumps(rows, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        method="POST",
        headers={
            "apikey": key,
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
            "Prefer": "resolution=merge-duplicates,return=minimal",
        },
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.status


def main():
    supabase_url = os.environ.get("SUPABASE_URL", "").strip()
    service_key = os.environ.get("SUPABASE_SERVICE_ROLE_KEY", "").strip()
    if not supabase_url or not service_key:
        print("Error: Set SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY environment variables first.")
        sys.exit(1)

    repo_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    questions_path = os.path.join(repo_root, "app", "src", "main", "assets", "questions.json")
    with open(questions_path, "r", encoding="utf-8") as f:
        questions = json.load(f)

    unit_rows = [
        {
            "id": u[0],
            "badge": u[1],
            "title": u[2],
            "exam_question_count": u[3],
            "subtopics_summary": u[4],
            "reference_url": u[5],
            "sort_order": u[6],
        }
        for u in UNITS
    ]
    post_upsert(supabase_url, service_key, "syllabus_units?on_conflict=id", unit_rows)
    print(f"Upserted {len(unit_rows)} syllabus_units.")

    batch_size = 200
    for i in range(0, len(questions), batch_size):
        chunk = questions[i : i + batch_size]
        rows = [
            {
                "id": q["id"],
                "unit_id": q["unitId"],
                "subtopic_code": q["subtopicCode"],
                "question": q["question"],
                "options": q["options"],
                "correct_index": q["correctIndex"],
                "explanation": q["explanation"],
                "is_active": True,
            }
            for q in chunk
        ]
        post_upsert(supabase_url, service_key, "mcq_questions?on_conflict=id", rows)
        print(f"Upserted MCQs {i + 1}..{i + len(chunk)} / {len(questions)}")

    print("Done! All data synced to Supabase.")


if __name__ == "__main__":
    main()
