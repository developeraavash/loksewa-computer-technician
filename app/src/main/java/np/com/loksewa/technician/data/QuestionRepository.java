package np.com.loksewa.technician.data;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import np.com.loksewa.technician.model.McqQuestion;
import np.com.loksewa.technician.model.SyllabusUnit;
import org.json.JSONArray;
import org.json.JSONObject;

public class QuestionRepository {
    private static final String ASSET_QUESTIONS_FILE = "questions.json";
    private static final String SUPABASE_CACHE_FILE = "supabase_questions.json";
    private static final String CUSTOM_QUESTIONS_FILE = "custom_questions.json";

    private final Context appContext;
    private final List<SyllabusUnit> syllabusUnits;
    private List<McqQuestion> cachedQuestions;

    public QuestionRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.syllabusUnits = buildOfficialSyllabusUnits();
    }

    public List<SyllabusUnit> getSyllabusUnits() {
        return syllabusUnits;
    }

    public synchronized List<McqQuestion> getAllQuestions() {
        if (cachedQuestions == null) {
            cachedQuestions = loadAllQuestionsInternal();
        }
        return cachedQuestions;
    }

    public synchronized void reloadQuestions() {
        cachedQuestions = loadAllQuestionsInternal();
    }

    public List<McqQuestion> getQuestionsByUnit(String unitId) {
        List<McqQuestion> result = new ArrayList<>();
        for (McqQuestion q : getAllQuestions()) {
            if (q.getUnitId().equals(unitId)) {
                result.add(q);
            }
        }
        return result;
    }

    public List<McqQuestion> getQuestionsByIds(Set<String> ids) {
        List<McqQuestion> result = new ArrayList<>();
        for (McqQuestion q : getAllQuestions()) {
            if (ids.contains(q.getId())) {
                result.add(q);
            }
        }
        return result;
    }

    /**
     * Builds an official 50-MCQ PSC Paper I Mock Exam following exact syllabus weightage:
     * Part I Section A (10) + Section B (10) + Part II Units 1..12 (3+3+2+2+2+2+3+2+2+3+2+4 = 30).
     */
    public List<McqQuestion> buildOfficialMockExam50() {
        List<McqQuestion> examSet = new ArrayList<>();
        List<McqQuestion> leftovers = new ArrayList<>();

        for (SyllabusUnit unit : syllabusUnits) {
            List<McqQuestion> pool = new ArrayList<>(getQuestionsByUnit(unit.getId()));
            Collections.shuffle(pool);
            int target = unit.getExamQuestionCount();
            int take = Math.min(target, pool.size());
            for (int i = 0; i < take; i++) {
                examSet.add(pool.get(i));
            }
            for (int i = take; i < pool.size(); i++) {
                leftovers.add(pool.get(i));
            }
        }

        if (examSet.size() < 50 && !leftovers.isEmpty()) {
            Collections.shuffle(leftovers);
            int needed = Math.min(50 - examSet.size(), leftovers.size());
            for (int i = 0; i < needed; i++) {
                examSet.add(leftovers.get(i));
            }
        }
        return examSet;
    }

    public int importCustomJsonPack(String jsonContent) throws Exception {
        JSONArray incoming = new JSONArray(jsonContent);
        List<McqQuestion> parsed = parseJsonArray(incoming);
        if (parsed.isEmpty()) {
            throw new IllegalArgumentException("No valid MCQs found in JSON array.");
        }

        File customFile = new File(appContext.getFilesDir(), CUSTOM_QUESTIONS_FILE);
        JSONArray merged = new JSONArray();
        if (customFile.exists()) {
            String existingRaw = readStream(new FileInputStream(customFile));
            JSONArray existingArr = new JSONArray(existingRaw);
            for (int i = 0; i < existingArr.length(); i++) {
                merged.put(existingArr.getJSONObject(i));
            }
        }
        for (int i = 0; i < incoming.length(); i++) {
            merged.put(incoming.getJSONObject(i));
        }

        try (FileOutputStream fos = new FileOutputStream(customFile)) {
            fos.write(merged.toString(2).getBytes(StandardCharsets.UTF_8));
        }
        reloadQuestions();
        return parsed.size();
    }

    public synchronized int saveSupabaseQuestionsToCache(List<McqQuestion> remoteQuestions) throws Exception {
        JSONArray arr = new JSONArray();
        for (McqQuestion q : remoteQuestions) {
            JSONObject obj = new JSONObject();
            obj.put("id", q.getId());
            obj.put("unitId", q.getUnitId());
            obj.put("subtopicCode", q.getSubtopicCode());
            obj.put("question", q.getQuestion());
            JSONArray opts = new JSONArray();
            for (String o : q.getOptions()) {
                opts.put(o);
            }
            obj.put("options", opts);
            obj.put("correctIndex", q.getCorrectIndex());
            obj.put("explanation", q.getExplanation());
            arr.put(obj);
        }
        File cacheFile = new File(appContext.getFilesDir(), SUPABASE_CACHE_FILE);
        try (FileOutputStream fos = new FileOutputStream(cacheFile)) {
            fos.write(arr.toString(2).getBytes(StandardCharsets.UTF_8));
        }
        reloadQuestions();
        return remoteQuestions.size();
    }

    private List<McqQuestion> loadAllQuestionsInternal() {
        Map<String, McqQuestion> byId = new LinkedHashMap<>();
        try (InputStream is = appContext.getAssets().open(ASSET_QUESTIONS_FILE)) {
            String raw = readStream(is);
            for (McqQuestion q : parseJsonArray(new JSONArray(raw))) {
                byId.put(q.getId(), q);
            }
        } catch (Exception ignored) {
        }

        File supabaseCache = new File(appContext.getFilesDir(), SUPABASE_CACHE_FILE);
        if (supabaseCache.exists()) {
            try (InputStream is = new FileInputStream(supabaseCache)) {
                String raw = readStream(is);
                for (McqQuestion q : parseJsonArray(new JSONArray(raw))) {
                    byId.put(q.getId(), q);
                }
            } catch (Exception ignored) {
            }
        }

        File customFile = new File(appContext.getFilesDir(), CUSTOM_QUESTIONS_FILE);
        if (customFile.exists()) {
            try (InputStream is = new FileInputStream(customFile)) {
                String raw = readStream(is);
                for (McqQuestion q : parseJsonArray(new JSONArray(raw))) {
                    byId.put(q.getId(), q);
                }
            } catch (Exception ignored) {
            }
        }
        return new ArrayList<>(byId.values());
    }

    private List<McqQuestion> parseJsonArray(JSONArray arr) throws Exception {
        List<McqQuestion> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.getJSONObject(i);
            JSONArray optsJson = obj.getJSONArray("options");
            if (optsJson.length() < 4) {
                continue;
            }
            String[] opts = new String[4];
            for (int j = 0; j < 4; j++) {
                opts[j] = optsJson.getString(j);
            }
            String id = obj.optString("id", "CUSTOM_" + i + "_" + obj.getString("question").hashCode());
            String unitId = obj.optString("unitId", "U1");
            String subtopic = obj.optString("subtopicCode", unitId);
            String question = obj.getString("question");
            int correctIndex = obj.getInt("correctIndex");
            String explanation = obj.optString("explanation", "");
            if (correctIndex >= 0 && correctIndex < 4) {
                list.add(new McqQuestion(id, unitId, subtopic, question, opts, correctIndex, explanation));
            }
        }
        return list;
    }

    private String readStream(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private List<SyllabusUnit> buildOfficialSyllabusUnits() {
        List<SyllabusUnit> units = new ArrayList<>();

        units.add(new SyllabusUnit(
                "P1_GA",
                "Paper I · Part I (A)",
                "General Awareness (सामान्य ज्ञान)",
                10,
                "1.1 Geography · 1.2 History/Culture · 1.3 Economy · 1.7 Constitution · 1.8 UN & SAARC/BIMSTEC",
                Arrays.asList(
                        "1.1 Geographical condition of Nepal, natural resources and means",
                        "1.2 Historical, cultural and social condition of Nepal",
                        "1.3 Economic condition of Nepal and current periodic plan",
                        "1.4 Biodiversity, sustainable development, environment, climate change & population",
                        "1.5 Major achievements of science and technology impacting human life",
                        "1.6 Public health, disease, food and nutrition",
                        "1.7 Constitution of Nepal (Parts 1 to 5 and Schedules)",
                        "1.8 United Nations and its specialized agencies",
                        "1.9 Regional organizations: SAARC, BIMSTEC, ASEAN and European Union",
                        "1.10 Contemporary national and international affairs"),
                "https://psc.gov.np/"));

        units.add(new SyllabusUnit(
                "P1_PM",
                "Paper I · Part I (B)",
                "Public Management (सार्वजनिक व्यवस्थापन)",
                10,
                "2.1 Office Procedure (Darta/Chalani/Tippani) · 2.2 Civil Service Act · 2.5 Budget · 2.8 Public Charter",
                Arrays.asList(
                        "2.1 Office Management: Office, Assistant Staff duties, Resources, Communication, Darta/Chalani, Filing, Circular, Tippani & Record Management",
                        "2.2 Civil Service Act & Regulation: Formation, Recruitment, Posting, Transfer, Promotion, Leave, Departmental Punishment, Retirement & Code of Conduct",
                        "2.3 Ministry of Federal Affairs and General Administration (MoFAGA)",
                        "2.4 Constitutional Bodies of Nepal",
                        "2.5 Government Budget, Accounting and Auditing system",
                        "2.6 Public Service Delivery: Meaning, agencies, methods and mediums",
                        "2.7 Human Rights, Good Governance and Right to Information (RTI)",
                        "2.8 Citizen / Public Charter (सार्वजनिक बडापत्र)",
                        "2.9 Management concepts: Direction, Control, Coordination, Decision-making, Motivation & Leadership",
                        "2.10 Human Values, Civic Duties, Responsibilities and Discipline"),
                "https://psc.gov.np/"));

        units.add(new SyllabusUnit(
                "U1",
                "Part II · Unit 1",
                "Computer Fundamentals",
                3,
                "1.1 Types & Characteristics · 1.2 Hardware/Software · 1.3 ASCII & Unicode · 1.4 Semiconductors & ICs · 1.5 Mobile Devices",
                Arrays.asList(
                        "1.1 Introduction, Characteristics, Types and Applications of Computer",
                        "1.2.1 Hardware: Input Unit, CPU, Output Unit, and Storage devices",
                        "1.2.2 Software: Definition and types of Software",
                        "1.3 Introduction to ASCII, Unicode standards and font types",
                        "1.4.1 Difference between vacuum tube and semiconductor",
                        "1.4.2 Basic concept of integrated circuits (ICs) and its use",
                        "1.4.3 Communication System: definition, types and elements",
                        "1.5 Smart phone, tablets and computing devices"),
                "https://www.sanfoundry.com/1000-computer-fundamentals-questions-answers/"));

        units.add(new SyllabusUnit(
                "U2",
                "Part II · Unit 2",
                "Hardware Maintenance and Troubleshooting",
                3,
                "2.1 BIOS, Motherboard, RAM/Chipsets,CRT/LCD/LED, BNC/RJ45/HDMI/DVI, UPS · 2.2 Troubleshooting · 2.3 Backup & Recovery",
                Arrays.asList(
                        "2.1.1 Configure and apply BIOS settings",
                        "2.1.2 Motherboard components: RAM slots, Chipsets, Jumpers, CPU sockets",
                        "2.1.3 Installing and configuring expansion cards (Sound, Network, Graphics)",
                        "2.1.4 Installing and configuring storage devices",
                        "2.1.5 Types and features of display devices (CRT, LCD, LED, Plasma)",
                        "2.1.6 Connector types (BNC, RJ45, HDMI, DVI) and associated cables",
                        "2.1.7 Installing and configuring peripherals (Mouse, Keyboard, Scanner, Printer, Speaker)",
                        "2.1.8 Setting UPS and Power Backup",
                        "2.2 Troubleshooting peripherals, connectivity, memory, CPU, storage, display, OS & software",
                        "2.3 Data Backup and recovery: Concepts and Methods"),
                "https://www.sanfoundry.com/computer-hardware-questions-answers/"));

        units.add(new SyllabusUnit(
                "U3",
                "Part II · Unit 3",
                "Operating System",
                2,
                "3.1 OS Types & Functions · 3.4 Windows & Unix · 3.6 Disks/Partitions · 3.7 Directory Service, Users & Permissions · 3.10 Server OS",
                Arrays.asList(
                        "3.1 Introduction, types and functions of operating systems",
                        "3.2 Basic components of the operating systems",
                        "3.3 Concept of file, folder, shortcut, desktop, etc.",
                        "3.4 Introduction to the Windows family and Unix family of products",
                        "3.5 Installation, backup, recovery and optimization of operating system",
                        "3.6 Managing information storage, disks and partitions",
                        "3.7 Managing Directory Service, Users, Groups and Permissions",
                        "3.8 Sharing file, folder, printer, application, etc.",
                        "3.9 Installation and configuration of device drivers, applications, fonts",
                        "3.10 Installation of Operating System in Server Setup"),
                "https://www.sanfoundry.com/operating-system-questions-answers/"));

        units.add(new SyllabusUnit(
                "U4",
                "Part II · Unit 4",
                "Networking",
                2,
                "4.1 Topologies · 4.4 OSI Model · 4.5 TCP/UDP Ports · 4.6 Switch/Router/Firewall · 4.7 PING/TRACERT/NSLOOKUP · 4.9 IP/Subnet/DNS/DHCP",
                Arrays.asList(
                        "4.1 Basic Networking: definition, types, and topologies",
                        "4.2 Client-server and peer-to-peer network",
                        "4.3 Connectivity and media: Network cables and connectors",
                        "4.4 OSI Reference model",
                        "4.5 Common TCP and UDP ports, protocols, and purpose (HTTP, FTP, SSH, SMTP, DNS, DHCP)",
                        "4.6 Network devices: Switch, Router, Access Point, Modem, Firewall",
                        "4.7 Network utilities: IPCONFIG, PING, TRACERT, NSLOOKUP",
                        "4.8 Network cabling and cable testing",
                        "4.9 IP Addressing, subnet mask, gateway, DNS, static & dynamic (DHCP) assignment",
                        "4.10 Cloud-based services (Dropbox, Google Cloud, iCloud, etc.)"),
                "https://www.sanfoundry.com/computer-network-questions-answers/"));

        units.add(new SyllabusUnit(
                "U5",
                "Part II · Unit 5",
                "Computer Architecture",
                2,
                "5.1 Sequential Circuits, Von Neumann/Harvard, RISC/CISC · 5.2 Bus & Instruction Cycle · 5.4 Addressing Modes · 5.5 Interrupts & DMA · 5.6 Memory",
                Arrays.asList(
                        "5.1 Sequential circuits, state table/diagram, Von Neumann vs Harvard, RISC vs CISC architecture",
                        "5.2 Data representation, arithmetic operations, bus structures, instruction cycle & excitation cycle",
                        "5.3 Processing Unit: instruction formats, arithmetic and logical instructions",
                        "5.4 Addressing modes",
                        "5.5 I/O Organization: I/O programming, memory-mapped I/O, interrupt system, DMA",
                        "5.6 Memory Systems (Cache, Primary, Virtual, Secondary hierarchy)"),
                "https://www.sanfoundry.com/computer-organization-questions-answers/"));

        units.add(new SyllabusUnit(
                "U6",
                "Part II · Unit 6",
                "Database Management System",
                2,
                "6.1 DBMS · 6.2 Normalization (1NF–BCNF) · 6.3 Tables/Keys/Indexing · 6.6 SQL Queries · 6.7 Forms/Reports · 6.8 MySQL & PostgreSQL",
                Arrays.asList(
                        "6.1 Introduction to Database and Database Management System",
                        "6.2 Database design and Normalization",
                        "6.3 Basic concept of Tables, Fields, Records, Relationships and Indexing",
                        "6.4 Introduction to database applications",
                        "6.5 Common data types",
                        "6.6 Structured Query Language (SQL) statements (DDL, DML, DCL, TCL, Joins)",
                        "6.7 Creating, modifying and deleting forms/reports",
                        "6.8 Basics of MySQL and PostgreSQL Database"),
                "https://www.sanfoundry.com/1000-database-management-system-questions-answers/"));

        units.add(new SyllabusUnit(
                "U7",
                "Part II · Unit 7",
                "Application Package (Word, Excel, PowerPoint)",
                3,
                "7.1 Word Processing & Mail Merge · 7.2 Excel Formulas, Relative/Absolute Refs & Functions · 7.3 PowerPoint Slide Show & Animations",
                Arrays.asList(
                        "7.1 Word Processing: Formatting, Tables, Header/Footer, Footnotes, Section Breaks, AutoCorrect, Thesaurus, Mail Merge, Document Security & Printing",
                        "7.2 Spreadsheet: Workbooks, Cell Formatting, Relative ($A1) vs Absolute ($A$1) References, Built-in Functions, Charts & Page Setup",
                        "7.3 Presentation System: Formatting Slides, Slide Show & Animations, Tables/Charts/Org Charts, Exporting & Printing"),
                "https://www.sanfoundry.com/ms-office-mcqs/"));

        units.add(new SyllabusUnit(
                "U8",
                "Part II · Unit 8",
                "Programming Concept and Data Structure",
                2,
                "8.1 Procedural/Declarative/OOP · 8.2 Algorithm/Flowchart · 8.3 C, C++ & Java · 8.6 Linked List, Stack & Queue · 8.7 Recursion · 8.8 Sorting",
                Arrays.asList(
                        "8.1 Procedural, Declarative, Structural and Object-Oriented Programming",
                        "8.2 Concept of Algorithm, Flowchart and Pseudocode",
                        "8.3 Concept of C, C++ and JAVA Programming",
                        "8.4 Basic Concept of control, loop, array and function",
                        "8.5 Introduction of Data structure and Abstract Data Type (ADT)",
                        "8.6 Linear data structures: Lists, Linked Lists, Stacks, Queues",
                        "8.7 Recursive Algorithms",
                        "8.8 Sorting Algorithms (Bubble, Selection, Insertion, Merge, Quick)"),
                "https://www.sanfoundry.com/1000-data-structure-questions-answers/"));

        units.add(new SyllabusUnit(
                "U9",
                "Part II · Unit 9",
                "Web Technology, Social Media and Video Conference",
                2,
                "9.1 CMS · 9.2–9.3 HTML Tags/Forms/Tables/Frames · 9.4 CSS & RSS · 9.5 Web & Proxy Server · 9.6 E-Governance Social Media · 9.7 Zoom/Meet/Teams",
                Arrays.asList(
                        "9.1 Introduction to Web Page and Content Management System (CMS)",
                        "9.2–9.3 HTML document: Tags, Text, Hyperlinks, Images, Lists, Forms, Tables, Frames",
                        "9.4 Cascading Style Sheet (CSS), Rich Site Summary (RSS) and social networking",
                        "9.5 Concept of Web server and Proxy server",
                        "9.6 Use of Social Media in governance: Platforms, Govt applications & management",
                        "9.7 Use of Video Conference tools (Zoom, Google Meet, Microsoft Teams)"),
                "https://www.sanfoundry.com/1000-html-questions-answers/"));

        units.add(new SyllabusUnit(
                "U10",
                "Part II · Unit 10",
                "Cyber Security",
                3,
                "10.2 Phishing/DDoS/Malware · 10.3 IAM · 10.4 Firewall/IDS/IPS · 10.5 Encryption/Hashing/Digital Signature · 10.7 BCP · 10.8 ISO 27001",
                Arrays.asList(
                        "10.1 Introduction to Cyber Security (CIA Triad)",
                        "10.2 Threats: Social engineering, DDoS, Phishing, Spyware, Viruses, Worms, Trojans",
                        "10.3 Identity and Access Management (IAM)",
                        "10.4 Security Engineering: Firewalls, Router/Switch security, IDS & IPS, Email Filtering, Vulnerability Scanning, Antivirus",
                        "10.5 Cryptography: Encryption/Decryption, Hashing, Digital Signature",
                        "10.6 Application Security",
                        "10.7 Business Continuity Planning (BCP)",
                        "10.8 Introduction to Security Standards: ISO/IEC 27001"),
                "https://www.sanfoundry.com/cyber-security-questions-answers/"));

        units.add(new SyllabusUnit(
                "U11",
                "Part II · Unit 11",
                "Software Engineering",
                2,
                "11.1 SDLC (Waterfall, Spiral, Agile, RAD) · 11.2 Project/Risk Mgmt · 11.3 SRS · 11.4 Design · 11.5 Unit/Integration/Regression Testing · 11.6 Maintenance",
                Arrays.asList(
                        "11.1 SDLC & Process Models: Waterfall, Prototyping, Incremental, Spiral, Agile, RAD",
                        "11.2 Software Project Management: Planning, Control, Risk, Cost (COCOMO), Configuration Mgmt, QA & Metrics",
                        "11.3 Software Requirements: Analysis, SRS, Static & Dynamic specifications, Review",
                        "11.4 Software Design: Reuse, Design for change, Cohesion/Coupling, Validation",
                        "11.5 Implementation & Testing: Standards, Modularity, Unit, Integration & Regression testing",
                        "11.6 Software Maintenance: Corrective, Adaptive, Perfective & Preventive maintenance"),
                "https://www.sanfoundry.com/software-engineering-questions-answers/"));

        units.add(new SyllabusUnit(
                "U12",
                "Part II · Unit 12",
                "Relevant Legislations and Institutions",
                4,
                "12.1 ICT Policy 2072 · 12.2 Electronic Transaction Act 2063 · 12.3 ITERT 2075 · 12.4 Govt Website Directive 2078 · 12.5 MoCIT, DoIT, NITC/GIDC & SOC",
                Arrays.asList(
                        "12.1 ICT Policy, 2072",
                        "12.2 Electronic Transaction Act (ETA), 2063",
                        "12.3 Information Technology Emergency Response Team (ITERT) Operation and Management Directive, 2075",
                        "12.4 Government Website Development and Management Directive, 2078",
                        "12.5.1 Ministry of Communication and Information Technology (MoCIT)",
                        "12.5.2 Department of Information Technology (DoIT)",
                        "12.5.3 National Information Technology Center (NITC) / Government Integrated Data Center (GIDC)",
                        "12.5.4 Security Operation / Monitoring Center (SOC)"),
                "https://mocit.gov.np/"));

        return units;
    }
}
