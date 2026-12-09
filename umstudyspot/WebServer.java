package umstudyspot;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Built-in local HTTP server using standard Java SE (com.sun.net.httpserver.HttpServer).
 * Hosts an Apple-Maps-inspired 2.5D/3D UM campus map HTML portal at http://localhost:8080.
 */
public class WebServer {

    private static HttpServer server = null;
    private static int activePort = 8080;

    public static void start(int port) {
        if (server != null) return;
        try {
            server = HttpServer.create(new InetSocketAddress(port), 0);
            activePort = port;
        } catch (IOException e) {
            try {
                server = HttpServer.create(new InetSocketAddress(port + 1), 0);
                activePort = port + 1;
            } catch (IOException ex) {
                System.out.println("[WebServer] Could not bind port: " + ex.getMessage());
                server = null;
                return;
            }
        }
        server.createContext("/", new HomeHandler());
        server.createContext("/assets/", new AssetHandler());
        server.createContext("/api/spaces", new SpacesHandler());
        server.createContext("/api/checkin", new CheckInOutHandler(true));
        server.createContext("/api/checkout", new CheckInOutHandler(false));
        server.createContext("/api/history", new HistoryHandler());
        server.createContext("/api/reviews", new ReviewsHandler());
        server.createContext("/api/recommend", new RecommendHandler());
        server.createContext("/api/admin/add", new AdminAddHandler());
        server.createContext("/api/admin/reset", new AdminResetHandler());
        server.createContext("/api/admin/report", new AdminReportHandler());
        server.setExecutor(null);
        server.start();
        System.out.println("Web Map running at: " + getUrl());
    }

    public static void openInBrowser() {
        if (server == null) start(8080);
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(new URI(getUrl()));
            }
        } catch (Exception e) {
            System.out.println("Please open in your browser: " + getUrl());
        }
    }

    public static void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    public static String getUrl() {
        return "http://localhost:" + activePort;
    }

    public static String getStatusText() {
        return (server != null) ? ("Running at " + getUrl()) : "Stopped";
    }

    private static void sendResponse(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType + "; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String readBody(HttpExchange ex) throws IOException {
        InputStream is = ex.getRequestBody();
        byte[] buffer = new byte[4096];
        StringBuilder sb = new StringBuilder();
        int read;
        while ((read = is.read(buffer)) != -1) {
            sb.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static String getParam(String queryOrBody, String key) {
        if (queryOrBody == null || queryOrBody.isEmpty()) return "";
        String[] pairs = queryOrBody.split("&");
        for (int i = 0; i < pairs.length; i++) {
            int eq = pairs[i].indexOf('=');
            if (eq > 0) {
                String k = decode(pairs[i].substring(0, eq));
                if (k.equals(key)) return decode(pairs[i].substring(eq + 1));
            }
        }
        return "";
    }

    private static String decode(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static String escJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') sb.append("\\\\");
            else if (c == '"') sb.append("\\\"");
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else sb.append(c);
        }
        return sb.toString();
    }

    private static class AssetHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            String path = ex.getRequestURI().getPath();
            String name = path.substring("/assets/".length());
            if (name.contains("..") || name.contains("/") || name.contains("\\")) {
                sendResponse(ex, 403, "text/plain", "Forbidden");
                return;
            }
            File file = new File("assets", name);
            if (!file.exists() || !file.isFile()) {
                sendResponse(ex, 404, "text/plain", "Not found");
                return;
            }
            String mime = name.endsWith(".png") ? "image/png" : "image/jpeg";
            byte[] data = Files.readAllBytes(file.toPath());
            ex.getResponseHeaders().set("Content-Type", mime);
            ex.getResponseHeaders().set("Cache-Control", "max-age=3600");
            ex.sendResponseHeaders(200, data.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(data);
            }
        }
    }

    private static class HomeHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            sendResponse(ex, 200, "text/html", buildHtmlPage());
        }
    }

    private static class SpacesHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            StringBuilder json = new StringBuilder("[");
            synchronized (StudySpace.class) {
                for (int i = 0; i < StudySpace.spaceCount; i++) {
                    StudySpace sp = StudySpace.spaces[i];
                    if (i > 0) json.append(",");
                    String cat = (sp instanceof LibraryZone) ? "LIBRARY"
                            : (sp instanceof DiscussionRoom) ? "DISCUSSION" : "CAFE";
                    double avg = Review.getAverageRating(sp.getSpaceId());
                    json.append("{")
                        .append("\"id\":\"").append(escJson(sp.getSpaceId())).append("\",")
                        .append("\"name\":\"").append(escJson(sp.getName())).append("\",")
                        .append("\"category\":\"").append(cat).append("\",")
                        .append("\"location\":\"").append(escJson(sp.getLocation())).append("\",")
                        .append("\"maxCapacity\":").append(sp.getMaxCapacity()).append(",")
                        .append("\"availableSeats\":").append(sp.getAvailableSeats()).append(",")
                        .append("\"occupancyPct\":").append(String.format("%.1f", sp.getOccupancyPercentage())).append(",")
                        .append("\"wifi\":").append(sp.isHasWifi()).append(",")
                        .append("\"sockets\":").append(sp.isHasSockets()).append(",")
                        .append("\"aircon\":").append(sp.isHasAircon()).append(",")
                        .append("\"avgRating\":").append(String.format("%.1f", avg))
                        .append("}");
                }
            }
            json.append("]");
            sendResponse(ex, 200, "application/json", json.toString());
        }
    }

    private static class CheckInOutHandler implements HttpHandler {
        private final boolean isCheckIn;
        CheckInOutHandler(boolean isCheckIn) { this.isCheckIn = isCheckIn; }
        @Override
        public void handle(HttpExchange ex) throws IOException {
            String id = getParam(ex.getRequestURI().getRawQuery(), "id");
            synchronized (StudySpace.class) {
                StudySpace sp = StudySpace.findById(id);
                if (sp == null) {
                    sendResponse(ex, 404, "application/json", "{\"ok\":false,\"message\":\"Space not found.\"}");
                    return;
                }
                try {
                    if (isCheckIn) {
                        sp.checkIn();
                        StudySpace.recordHistory(sp.getSpaceId(), sp.getName(), sp.getLocation(), "CHECK-IN");
                    } else {
                        sp.checkOut();
                        StudySpace.recordHistory(sp.getSpaceId(), sp.getName(), sp.getLocation(), "CHECK-OUT");
                    }
                    StudySpace.saveSpaces();
                    String msg = (isCheckIn ? "Checked in to " : "Checked out from ") + sp.getName()
                            + " (" + sp.getAvailableSeats() + "/" + sp.getMaxCapacity() + " free)";
                    sendResponse(ex, 200, "application/json", "{\"ok\":true,\"message\":\"" + escJson(msg) + "\"}");
                } catch (InvalidInputException e) {
                    sendResponse(ex, 400, "application/json", "{\"ok\":false,\"message\":\"" + escJson(e.getMessage()) + "\"}");
                }
            }
        }
    }

    private static class HistoryHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            StringBuilder json = new StringBuilder("[");
            boolean first = true;
            synchronized (StudySpace.class) {
                for (int i = StudySpace.historyCount - 1; i >= 0; i--) {
                    String line = StudySpace.checkInHistory[i];
                    if (line == null) continue;
                    String[] parts = line.split("\\|", -1);
                    if (parts.length < 5) continue;
                    if (!first) json.append(",");
                    first = false;
                    json.append("{\"time\":\"").append(escJson(parts[0]))
                        .append("\",\"spaceId\":\"").append(escJson(parts[1]))
                        .append("\",\"name\":\"").append(escJson(parts[2]))
                        .append("\",\"location\":\"").append(escJson(parts[3]))
                        .append("\",\"action\":\"").append(escJson(parts[4])).append("\"}");
                }
            }
            json.append("]");
            sendResponse(ex, 200, "application/json", json.toString());
        }
    }

    private static class ReviewsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
                String spaceId = getParam(ex.getRequestURI().getRawQuery(), "spaceId");
                StringBuilder json = new StringBuilder("[");
                boolean first = true;
                synchronized (Review.class) {
                    for (int i = 0; i < Review.reviewCount; i++) {
                        Review r = Review.reviews[i];
                        if (spaceId.isEmpty() || r.getSpaceId().equalsIgnoreCase(spaceId)) {
                            if (!first) json.append(",");
                            first = false;
                            json.append("{\"matricNo\":\"").append(escJson(r.getStudentName()))
                                .append("\",\"rating\":").append(r.getRating())
                                .append(",\"comment\":\"").append(escJson(r.getComment())).append("\"}");
                        }
                    }
                }
                json.append("]");
                sendResponse(ex, 200, "application/json", json.toString());
            } else if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                String body = readBody(ex);
                String spaceId = getParam(body, "spaceId").trim();
                String matricNo = getParam(body, "matricNo").trim();
                String ratingStr = getParam(body, "rating").trim();
                String comment = getParam(body, "comment").trim().replace("|", "/");
                if (spaceId.isEmpty() || matricNo.isEmpty() || comment.isEmpty() || StudySpace.findById(spaceId) == null) {
                    sendResponse(ex, 400, "application/json", "{\"ok\":false,\"message\":\"Valid Space, Matric No and Comment are required.\"}");
                    return;
                }
                int rating;
                try {
                    rating = Integer.parseInt(ratingStr);
                    if (rating < Review.MIN_RATING || rating > Review.MAX_RATING) throw new InvalidInputException("Rating must be 1-5.");
                } catch (Exception e) {
                    sendResponse(ex, 400, "application/json", "{\"ok\":false,\"message\":\"Rating must be 1-5.\"}");
                    return;
                }
                synchronized (Review.class) {
                    Review r = new Review(Review.nextReviewId(), spaceId.toUpperCase(), matricNo, rating, comment);
                    if (Review.addReview(r)) {
                        Review.saveReviews();
                        sendResponse(ex, 200, "application/json", "{\"ok\":true,\"message\":\"Review submitted!\"}");
                    } else {
                        sendResponse(ex, 400, "application/json", "{\"ok\":false,\"message\":\"Review storage full.\"}");
                    }
                }
            }
        }
    }

    private static class RecommendHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            String body = readBody(ex);
            String goal = getParam(body, "goal");
            if (goal.isEmpty()) goal = "quiet study with wifi and sockets";
            boolean wifi = "true".equalsIgnoreCase(getParam(body, "wifi"));
            boolean sockets = "true".equalsIgnoreCase(getParam(body, "sockets"));
            boolean aircon = "true".equalsIgnoreCase(getParam(body, "aircon"));
            String rec = MainApp.getSmartRecommendation("UM Web Student", goal, wifi, sockets, aircon);
            sendResponse(ex, 200, "application/json", "{\"ok\":true,\"recommendation\":\"" + escJson(rec) + "\"}");
        }
    }

    private static class AdminAddHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            String body = readBody(ex);
            User admin = MainApp.userManager.login("admin", getParam(body, "adminPass"));
            if (admin == null || !(admin instanceof AdminUser)) {
                sendResponse(ex, 403, "application/json", "{\"ok\":false,\"message\":\"Invalid Admin password.\"}");
                return;
            }
            String type = getParam(body, "type").toUpperCase();
            String id = getParam(body, "id").trim().toUpperCase().replace("|", "/");
            String name = getParam(body, "name").trim().replace("|", "/");
            String loc = getParam(body, "location").trim().replace("|", "/");
            String extra = getParam(body, "extra").trim().replace("|", "/");
            boolean wifi = "true".equalsIgnoreCase(getParam(body, "wifi"));
            boolean sockets = "true".equalsIgnoreCase(getParam(body, "sockets"));
            boolean aircon = "true".equalsIgnoreCase(getParam(body, "aircon"));
            int cap;
            try {
                cap = Integer.parseInt(getParam(body, "capacity").trim());
                if (cap < 1 || cap > 1000) throw new NumberFormatException();
            } catch (Exception e) {
                sendResponse(ex, 400, "application/json", "{\"ok\":false,\"message\":\"Capacity must be 1-1000.\"}");
                return;
            }
            if (id.isEmpty() || name.isEmpty() || loc.isEmpty() || StudySpace.findById(id) != null) {
                sendResponse(ex, 400, "application/json", "{\"ok\":false,\"message\":\"Unique ID, Name, and Location required.\"}");
                return;
            }
            StudySpace sp = type.equals("LIBRARY")
                    ? new LibraryZone(id, name, loc, cap, 0, wifi, sockets, aircon, "true".equalsIgnoreCase(extra))
                    : type.equals("DISCUSSION")
                    ? new DiscussionRoom(id, name, loc, cap, 0, wifi, sockets, aircon, "true".equalsIgnoreCase(extra))
                    : new CafeStudySpot(id, name, loc, cap, 0, wifi, sockets, aircon, extra.isEmpty() ? "8AM-8PM" : extra, "RM8-RM15");
            synchronized (StudySpace.class) {
                StudySpace.addSpace(sp);
                StudySpace.saveSpaces();
            }
            sendResponse(ex, 200, "application/json", "{\"ok\":true,\"message\":\"Added " + escJson(name) + "!\"}");
        }
    }

    private static class AdminResetHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            String body = readBody(ex);
            User admin = MainApp.userManager.login("admin", getParam(body, "adminPass"));
            if (admin == null || !(admin instanceof AdminUser)) {
                sendResponse(ex, 403, "application/json", "{\"ok\":false,\"message\":\"Invalid Admin password.\"}");
                return;
            }
            synchronized (StudySpace.class) {
                for (int i = 0; i < StudySpace.spaceCount; i++) StudySpace.spaces[i].setOccupiedSeats(0);
                StudySpace.saveSpaces();
            }
            sendResponse(ex, 200, "application/json", "{\"ok\":true,\"message\":\"All spaces reset to 0 occupied seats.\"}");
        }
    }

    private static class AdminReportHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            StringBuilder sb = new StringBuilder("STUDY4UM LIVE REPORT\n\n");
            synchronized (StudySpace.class) {
                for (int i = 0; i < StudySpace.spaceCount; i++) {
                    StudySpace sp = StudySpace.spaces[i];
                    sb.append(String.format("[%s] %-34s | %3d/%3d free\n",
                            sp.getSpaceId(), sp.getName(), sp.getAvailableSeats(), sp.getMaxCapacity()));
                }
            }
            sendResponse(ex, 200, "text/plain", sb.toString());
        }
    }

    private static String buildHtmlPage() {
        return "<!DOCTYPE html>\n"
            + "<html lang=\"en\">\n"
            + "<head>\n"
            + "<meta charset=\"UTF-8\">\n"
            + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n"
            + "<title>Study4UM - Campus Map &amp; AI</title>\n"
            + "<style>\n"
            + "  :root {\n"
            + "    --bg:#F2F1EC; --glass:rgba(255,255,255,0.80); --glass-solid:rgba(255,255,255,0.97);\n"
            + "    --accent:#007AFF; --sage:#2E7D5B; --text:#1C1C1E; --muted:#636366;\n"
            + "    --border:rgba(60,60,67,0.12); --ok:#34C759; --warn:#FF9500; --full:#FF3B30;\n"
            + "  }\n"
            + "  * { box-sizing:border-box; margin:0; padding:0; font-family:-apple-system,BlinkMacSystemFont,'SF Pro Text','Segoe UI',sans-serif; }\n"
            + "  html, body { width:100%; height:100%; overflow:hidden; background:var(--bg) url('/assets/bg.jpg') center/cover no-repeat fixed; color:var(--text); }\n"
            + "  .frosted { background:var(--glass); backdrop-filter:blur(24px) saturate(180%); -webkit-backdrop-filter:blur(24px) saturate(180%); border:1px solid rgba(255,255,255,0.68); box-shadow:0 12px 36px rgba(0,0,0,0.10); }\n"
            + "  .hidden { display:none !important; }\n"
            + "\n"
            + "  /* PAGE 1: Clean Landing Page (2 Buttons + Inline AI Chat) */\n"
            + "  #pageLanding { position:fixed; inset:0; z-index:50; display:flex; align-items:center; justify-content:center; padding:24px; background:linear-gradient(135deg, rgba(242,241,236,0.52), rgba(231,241,236,0.58)), url('/assets/bg.jpg') center/cover no-repeat; }\n"
            + "  .land-wrap { max-width:780px; width:100%; border-radius:30px; padding:28px 32px 32px; text-align:center; }\n"
            + "  .land-cover { position:relative; width:100%; height:190px; border-radius:20px; overflow:hidden; margin-bottom:20px; box-shadow:0 10px 26px rgba(0,0,0,0.12); }\n"
            + "  .land-cover img { width:100%; height:100%; object-fit:cover; display:block; }\n"
            + "  .land-cover-overlay { position:absolute; inset:0; background:linear-gradient(to top, rgba(16,28,22,0.78) 0%, rgba(16,28,22,0.18) 65%, transparent 100%); display:flex; flex-direction:column; align-items:center; justify-content:flex-end; padding:18px; color:#fff; }\n"
            + "  .land-cover-overlay .land-badge { background:rgba(255,255,255,0.22); backdrop-filter:blur(8px); color:#fff; margin-bottom:6px; }\n"
            + "  .land-cover-overlay .land-title { color:#fff; margin-bottom:0; text-shadow:0 2px 10px rgba(0,0,0,0.35); }\n"
            + "  .land-badge { display:inline-block; background:rgba(0,122,255,0.10); color:#0066D6; font-size:0.78rem; font-weight:700; padding:5px 12px; border-radius:999px; margin-bottom:12px; }\n"
            + "  .land-title { font-size:2.2rem; font-weight:800; letter-spacing:-0.5px; margin-bottom:8px; }\n"
            + "  .land-sub { color:var(--muted); font-size:0.98rem; margin-bottom:28px; }\n"
            + "  .land-btns { display:grid; grid-template-columns:1fr 1fr; gap:16px; }\n"
            + "  .hero-btn { border:1px solid var(--border); border-radius:22px; padding:28px 20px; cursor:pointer; text-align:left; transition:transform 0.15s, box-shadow 0.15s; background:rgba(255,255,255,0.88); }\n"
            + "  .hero-btn:hover { transform:translateY(-3px); box-shadow:0 14px 32px rgba(0,0,0,0.10); }\n"
            + "  .hero-btn.primary { background:linear-gradient(135deg,#007AFF,#2D9CDB); color:#fff; border:none; }\n"
            + "  .hero-ico { font-size:2rem; margin-bottom:10px; display:block; }\n"
            + "  .hero-h { font-size:1.2rem; font-weight:700; margin-bottom:4px; }\n"
            + "  .hero-p { font-size:0.85rem; opacity:0.82; }\n"
            + "  .land-chat-box { margin-top:20px; border-radius:20px; background:rgba(255,255,255,0.92); border:1px solid var(--border); overflow:hidden; text-align:left; display:none; flex-direction:column; height:360px; }\n"
            + "  .land-chat-box.open { display:flex; }\n"
            + "\n"
            + "  /* PAGE 2: Map Workspace */\n"
            + "  canvas#umMap { position:fixed; inset:0; width:100vw; height:100vh; display:block; cursor:grab; touch-action:none; }\n"
            + "  canvas#umMap:active { cursor:grabbing; }\n"
            + "  .top-pill { position:fixed; top:14px; left:50%; transform:translateX(-50%); z-index:20; border-radius:20px; padding:7px 14px; display:flex; align-items:center; gap:10px; white-space:nowrap; }\n"
            + "  .tab-bar { display:flex; background:rgba(0,0,0,0.06); padding:3px; border-radius:12px; gap:2px; }\n"
            + "  .tab-btn { border:none; background:transparent; padding:5px 11px; border-radius:9px; font-size:0.78rem; font-weight:600; color:var(--muted); cursor:pointer; }\n"
            + "  .tab-btn.active { background:#fff; color:var(--text); box-shadow:0 2px 6px rgba(0,0,0,0.08); }\n"
            + "  .loc-chip { background:rgba(0,122,255,0.12); color:#0066D6; padding:4px 10px; border-radius:999px; font-size:0.77rem; font-weight:600; }\n"
            + "  .map-ctrl { position:fixed; top:74px; right:18px; z-index:20; border-radius:16px; display:flex; flex-direction:column; overflow:hidden; }\n"
            + "  .ctrl-btn { background:transparent; border:none; border-bottom:1px solid var(--border); color:var(--text); width:42px; height:40px; font-size:0.95rem; font-weight:600; cursor:pointer; }\n"
            + "  .ctrl-btn:last-child { border-bottom:none; }\n"
            + "  .ctrl-btn:hover { background:rgba(0,0,0,0.05); }\n"
            + "\n"
            + "  .float-list { position:fixed; left:18px; top:72px; bottom:22px; width:365px; max-width:calc(100vw - 36px); z-index:15; border-radius:24px; display:flex; flex-direction:column; overflow:hidden; }\n"
            + "  .panel-head { padding:14px 16px 10px; border-bottom:1px solid var(--border); display:flex; justify-content:space-between; align-items:center; }\n"
            + "  .panel-head h2 { font-size:0.96rem; font-weight:700; }\n"
            + "  .preset-row { display:flex; gap:5px; flex-wrap:wrap; padding:8px 14px; border-bottom:1px solid var(--border); }\n"
            + "  .pill-btn { background:rgba(255,255,255,0.7); color:var(--text); border:1px solid var(--border); padding:4px 10px; border-radius:999px; font-size:0.74rem; font-weight:600; cursor:pointer; }\n"
            + "  .pill-btn.active, .pill-btn:hover { background:var(--accent); color:#fff; border-color:var(--accent); }\n"
            + "  .gacha-strip { display:flex; gap:8px; padding:10px 14px; border-bottom:1px solid var(--border); }\n"
            + "  .btn-gacha { flex:1; background:linear-gradient(135deg,#007AFF,#2D9CDB); color:#fff; border:none; padding:9px 12px; border-radius:12px; font-size:0.84rem; font-weight:600; cursor:pointer; }\n"
            + "  .btn-hist { background:rgba(255,255,255,0.85); color:var(--text); border:1px solid var(--border); padding:9px 12px; border-radius:12px; font-size:0.83rem; font-weight:600; cursor:pointer; }\n"
            + "  .filter-bar { padding:8px 14px; display:flex; flex-direction:column; gap:7px; border-bottom:1px solid var(--border); }\n"
            + "  .filter-row { display:flex; gap:6px; }\n"
            + "  input[type=text], input[type=number], input[type=password], select, textarea { background:rgba(255,255,255,0.88); color:var(--text); padding:8px 10px; border:1px solid var(--border); border-radius:10px; font-size:0.84rem; outline:none; }\n"
            + "  .filter-row input { flex:1; }\n"
            + "  .chk-row { display:flex; gap:10px; flex-wrap:wrap; font-size:0.76rem; color:var(--muted); }\n"
            + "  .chk { display:flex; align-items:center; gap:4px; cursor:pointer; }\n"
            + "  .list-scroll { flex:1; overflow-y:auto; padding:10px 12px; display:flex; flex-direction:column; gap:8px; }\n"
            + "  .space-item { background:rgba(255,255,255,0.72); border:1px solid var(--border); border-radius:16px; padding:11px; cursor:pointer; transition:all 0.15s; }\n"
            + "  .space-item:hover { background:rgba(255,255,255,0.95); }\n"
            + "  .space-item.highlight { border-color:var(--accent); box-shadow:0 0 0 2px rgba(0,122,255,0.22); background:#fff; }\n"
            + "  .item-top { display:flex; justify-content:space-between; align-items:flex-start; gap:6px; }\n"
            + "  .item-title { font-size:0.88rem; font-weight:700; }\n"
            + "  .dist-tag { background:rgba(0,122,255,0.10); color:#0066D6; font-size:0.72rem; font-weight:700; padding:2px 8px; border-radius:999px; white-space:nowrap; }\n"
            + "  .item-meta { font-size:0.77rem; color:var(--muted); margin-top:3px; }\n"
            + "  .seat-bar { display:flex; align-items:center; gap:8px; margin-top:6px; font-size:0.78rem; }\n"
            + "  .bar-bg { flex:1; height:5px; background:rgba(0,0,0,0.08); border-radius:999px; overflow:hidden; }\n"
            + "  .bar-fill { height:100%; background:var(--ok); }\n"
            + "  .bar-fill.warn { background:var(--warn); }\n"
            + "  .bar-fill.full { background:var(--full); }\n"
            + "  .btn-lg { flex:1; border:none; padding:9px 12px; border-radius:10px; cursor:pointer; font-weight:600; font-size:0.82rem; }\n"
            + "  .btn-in { background:var(--accent); color:#fff; }\n"
            + "  .btn-out { background:rgba(0,0,0,0.07); color:var(--text); }\n"
            + "  .btn-rev { background:rgba(255,149,0,0.14); color:#B25000; }\n"
            + "\n"
            + "  /* Floating Selected Spot Popover Card on Map */\n"
            + "  .spot-popover { position:fixed; bottom:24px; left:50%; transform:translateX(-50%); width:360px; max-width:calc(100vw - 40px); z-index:18; border-radius:22px; padding:16px; display:none; }\n"
            + "  .spot-popover.open { display:block; }\n"
            + "  .pop-head { display:flex; justify-content:space-between; align-items:flex-start; gap:8px; }\n"
            + "  .pop-title { font-size:1rem; font-weight:700; }\n"
            + "  .pop-meta { font-size:0.8rem; color:var(--muted); margin:4px 0 10px; }\n"
            + "  .pop-stats { display:grid; grid-template-columns:1fr 1fr 1fr; gap:8px; background:rgba(0,0,0,0.04); padding:8px; border-radius:12px; text-align:center; margin-bottom:10px; }\n"
            + "  .pop-actions { display:flex; gap:8px; }\n"
            + "\n"
            + "  /* PAGE 3: Locked Checked-In Focus Page (keeps AI Chatbox accessible!) */\n"
            + "  #pageCheckedIn { position:fixed; inset:0; z-index:40; display:none; align-items:center; justify-content:center; padding:24px; background:linear-gradient(135deg, rgba(227,244,234,0.60), rgba(242,241,236,0.68)), url('/assets/bg.jpg') center/cover no-repeat; }\n"
            + "  .focus-cover { width:100%; height:110px; object-fit:cover; border-radius:16px; margin-bottom:16px; box-shadow:0 6px 16px rgba(0,0,0,0.10); }\n"
            + "  #pageCheckedIn.open { display:flex; }\n"
            + "  .focus-card { max-width:500px; width:100%; border-radius:28px; padding:32px; text-align:center; }\n"
            + "  .focus-pill { display:inline-block; background:rgba(52,199,89,0.16); color:#1E7E34; font-weight:700; font-size:0.8rem; padding:5px 14px; border-radius:999px; margin-bottom:14px; }\n"
            + "  .focus-timer { font-size:2.4rem; font-weight:800; font-variant-numeric:tabular-nums; color:var(--accent); margin:14px 0; }\n"
            + "  .focus-info { background:rgba(0,0,0,0.04); border-radius:16px; padding:14px; margin:16px 0; text-align:left; font-size:0.86rem; line-height:1.55; }\n"
            + "\n"
            + "  /* Floating Right AI Chatbox (Always accessible on Map & Checked-In pages) */\n"
            + "  .float-chat { position:fixed; right:18px; bottom:22px; width:335px; max-width:calc(100vw - 36px); height:430px; z-index:45; border-radius:24px; display:flex; flex-direction:column; overflow:hidden; }\n"
            + "  .float-chat.minimized { height:48px; }\n"
            + "  .chat-head { padding:13px 16px; font-weight:700; font-size:0.9rem; display:flex; justify-content:space-between; align-items:center; cursor:pointer; border-bottom:1px solid var(--border); }\n"
            + "  .chat-msgs { flex:1; padding:12px; overflow-y:auto; display:flex; flex-direction:column; gap:8px; }\n"
            + "  .msg { max-width:90%; padding:9px 12px; border-radius:14px; font-size:0.83rem; line-height:1.4; white-space:pre-wrap; }\n"
            + "  .msg.ai { align-self:flex-start; background:rgba(255,255,255,0.92); border:1px solid var(--border); }\n"
            + "  .msg.user { align-self:flex-end; background:var(--accent); color:#fff; }\n"
            + "  .chips { display:flex; gap:5px; flex-wrap:wrap; padding:6px 10px; border-top:1px solid var(--border); }\n"
            + "  .chip { background:rgba(0,122,255,0.10); color:#0066D6; border:none; padding:4px 9px; border-radius:999px; font-size:0.73rem; font-weight:600; cursor:pointer; }\n"
            + "  .chat-foot { padding:8px 10px; border-top:1px solid var(--border); display:flex; flex-direction:column; gap:6px; }\n"
            + "  .send-row { display:flex; gap:6px; }\n"
            + "  .send-row input { flex:1; }\n"
            + "  .btn-send { background:var(--accent); color:#fff; border:none; padding:8px 14px; border-radius:10px; font-weight:600; cursor:pointer; }\n"
            + "\n"
            + "  .admin-link { position:fixed; bottom:4px; left:50%; transform:translateX(-50%); z-index:12; background:transparent; border:none; color:#8E8E93; font-size:0.7rem; cursor:pointer; opacity:0.65; }\n"
            + "  .admin-link:hover { opacity:1; color:var(--text); }\n"
            + "  .toast { position:fixed; top:68px; left:50%; transform:translateX(-50%); background:#1C1C1E; color:#fff; padding:10px 20px; border-radius:12px; z-index:999; display:none; font-weight:600; font-size:0.86rem; }\n"
            + "  .modal-bg { position:fixed; inset:0; background:rgba(0,0,0,0.35); backdrop-filter:blur(6px); display:none; align-items:center; justify-content:center; padding:16px; z-index:998; }\n"
            + "  .modal { background:var(--glass-solid); border-radius:20px; max-width:480px; width:100%; padding:20px; max-height:84vh; overflow-y:auto; box-shadow:0 20px 50px rgba(0,0,0,0.22); }\n"
            + "  .btn-sm { border:none; padding:7px 12px; border-radius:10px; cursor:pointer; font-weight:600; font-size:0.82rem; }\n"
            + "  .gacha-card { background:#F2F8FF; border:2px solid var(--accent); border-radius:14px; padding:16px; text-align:center; margin:12px 0; }\n"
            + "  pre { background:#1C1C1E; color:#F2F1EC; padding:10px; border-radius:10px; white-space:pre-wrap; font-size:0.79rem; margin-top:8px; }\n"
            + "  @media (max-width: 768px) {\n"
            + "    .land-wrap { padding: 16px; border-radius: 22px; }\n"
            + "    .land-cover { height: 130px; margin-bottom: 14px; }\n"
            + "    .land-btns { grid-template-columns: 1fr; gap: 10px; }\n"
            + "    .hero-btn { padding: 16px; }\n"
            + "    .top-pill { top: 8px; left: 8px; right: 8px; transform: none; width: auto; padding: 5px 8px; gap: 6px; justify-content: space-between; border-radius: 16px; }\n"
            + "    .top-pill .loc-chip { display: none; }\n"
            + "    .tab-btn { padding: 5px 8px; font-size: 0.73rem; }\n"
            + "    .float-list { left: 8px; right: 8px; width: auto; top: auto; bottom: 8px; height: 35vh; min-height: 215px; border-radius: 20px; }\n"
            + "    .panel-head { padding: 10px 12px 8px; }\n"
            + "    .preset-row { padding: 6px 10px; overflow-x: auto; flex-wrap: nowrap; }\n"
            + "    .gacha-strip { padding: 6px 10px; }\n"
            + "    .filter-bar { padding: 6px 10px; gap: 5px; }\n"
            + "    .spot-popover { left: 8px; right: 8px; bottom: 8px; transform: none; width: auto; z-index: 30; border-radius: 20px; padding: 14px; }\n"
            + "    .map-ctrl { top: auto; bottom: calc(35vh + 16px); right: 10px; }\n"
            + "    .float-chat { left: 8px; right: 8px; bottom: 8px; width: auto; height: 62vh; z-index: 48; }\n"
            + "    .float-chat.minimized { left: auto; right: 10px; top: 56px; bottom: auto; width: auto; height: 38px; border-radius: 999px; }\n"
            + "    .float-chat.minimized .chat-head { padding: 8px 14px; font-size: 0.8rem; gap: 8px; border-bottom: none; }\n"
            + "    .admin-link { top: 58px; left: 10px; bottom: auto; transform: none; background: rgba(255,255,255,0.82); padding: 5px 10px; border-radius: 999px; border: 1px solid var(--border); opacity: 0.9; }\n"
            + "  }\n"
            + "</style>\n"
            + "</head>\n"
            + "<body>\n"
            + "\n"
            + "<!-- PAGE 1: Landing Page (2 Buttons + Inline AI Chat) -->\n"
            + "<section id=\"pageLanding\">\n"
            + "  <div class=\"land-wrap frosted\">\n"
            + "    <div class=\"land-cover\">\n"
            + "      <img src=\"/assets/cover.jpg\" alt=\"Study4UM Cover\">\n"
            + "      <div class=\"land-cover-overlay\">\n"
            + "        <span class=\"land-badge\">Universiti Malaya \u00B7 Smart Study Finder</span>\n"
            + "        <h1 class=\"land-title\">Study4UM</h1>\n"
            + "      </div>\n"
            + "    </div>\n"
            + "    <p class=\"land-sub\">Choose how you want to find your next study spot on campus.</p>\n"
            + "    <div class=\"land-btns\">\n"
            + "      <button class=\"hero-btn primary\" onclick=\"openLandingAI()\">\n"
            + "        <span class=\"hero-ico\">&#10024;</span>\n"
            + "        <div class=\"hero-h\">AI Study Assistant</div>\n"
            + "        <div class=\"hero-p\">Chat right here to get smart spot recommendations.</div>\n"
            + "      </button>\n"
            + "      <button class=\"hero-btn\" onclick=\"enterMapPage()\">\n"
            + "        <span class=\"hero-ico\">&#128506;</span>\n"
            + "        <div class=\"hero-h\">Explore Campus Map</div>\n"
            + "        <div class=\"hero-p\">Interactive 2.5D &amp; Top-Down UM map with live seats.</div>\n"
            + "      </button>\n"
            + "    </div>\n"
            + "    <div class=\"land-chat-box\" id=\"landChatBox\">\n"
            + "      <div class=\"chat-msgs\" id=\"landChatMsgs\">\n"
            + "        <div class=\"msg ai\">Hi! Tell me what kind of study environment you need (e.g. quiet with sockets, group room, or 24-hour spot).</div>\n"
            + "      </div>\n"
            + "      <div class=\"chips\">\n"
            + "        <button class=\"chip\" onclick=\"landQuickAsk('Quiet solo revision with sockets')\">Quiet + Sockets</button>\n"
            + "        <button class=\"chip\" onclick=\"landQuickAsk('Group discussion with whiteboard')\">Group Room</button>\n"
            + "        <button class=\"chip\" onclick=\"landQuickAsk('24-hour late night spot')\">24h Spot</button>\n"
            + "        <button class=\"chip\" onclick=\"enterMapPage()\">Open Map &rarr;</button>\n"
            + "      </div>\n"
            + "      <div class=\"chat-foot\">\n"
            + "        <div class=\"send-row\">\n"
            + "          <input type=\"text\" id=\"landAiGoal\" placeholder=\"Ask AI for a UM study spot...\" onkeydown=\"if(event.key==='Enter') sendLandChat();\">\n"
            + "          <button class=\"btn-send\" onclick=\"sendLandChat()\">Send</button>\n"
            + "        </div>\n"
            + "      </div>\n"
            + "    </div>\n"
            + "  </div>\n"
            + "</section>\n"
            + "\n"
            + "<!-- PAGE 2: Interactive Campus Map Page -->\n"
            + "<div id=\"pageMap\" class=\"hidden\">\n"
            + "  <canvas id=\"umMap\"></canvas>\n"
            + "\n"
            + "  <div class=\"top-pill frosted\">\n"
            + "    <button class=\"tab-btn\" onclick=\"backToLanding()\">&larr; Home</button>\n"
            + "    <div class=\"tab-bar\">\n"
            + "      <button class=\"tab-btn active\" id=\"tabIso\" onclick=\"setViewMode('iso', this)\">2.5D Map</button>\n"
            + "      <button class=\"tab-btn\" id=\"tabTop\" onclick=\"setViewMode('top', this)\">Top-Down</button>\n"
            + "      <button class=\"tab-btn\" onclick=\"rotateView()\">&#8635; Rotate</button>\n"
            + "    </div>\n"
            + "    <span style=\"font-size:0.82rem;color:var(--muted);\">Free: <b id=\"kpiFree\" style=\"color:var(--text);\">-</b></span>\n"
            + "    <span class=\"loc-chip\" id=\"myLocLabel\">&#128205; Central Library</span>\n"
            + "  </div>\n"
            + "\n"
            + "  <div class=\"map-ctrl frosted\">\n"
            + "    <button class=\"ctrl-btn\" onclick=\"zoomMap(1.15)\">+</button>\n"
            + "    <button class=\"ctrl-btn\" onclick=\"zoomMap(0.87)\">&minus;</button>\n"
            + "    <button class=\"ctrl-btn\" onclick=\"resetView()\" title=\"Center\">&#10148;</button>\n"
            + "  </div>\n"
            + "\n"
            + "  <aside class=\"float-list frosted\" id=\"floatList\">\n"
            + "    <div class=\"panel-head\">\n"
            + "      <h2>Nearest Study Spots</h2>\n"
            + "      <span style=\"font-size:0.75rem;color:var(--muted);\" id=\"kpiSpaces\">-</span>\n"
            + "    </div>\n"
            + "    <div class=\"preset-row\">\n"
            + "      <button class=\"pill-btn active\" onclick=\"setMyLoc(49, 46, 'Central Library', this)\">Central Lib</button>\n"
            + "      <button class=\"pill-btn\" onclick=\"setMyLoc(24, 18, 'FSKTM', this)\">FSKTM</button>\n"
            + "      <button class=\"pill-btn\" onclick=\"setMyLoc(13, 34, 'KK12', this)\">KK12</button>\n"
            + "      <button class=\"pill-btn\" onclick=\"setMyLoc(48, 77, 'Engineering', this)\">Engineering</button>\n"
            + "      <button class=\"pill-btn\" onclick=\"setMyLoc(69, 86, 'Medicine', this)\">Medicine</button>\n"
            + "    </div>\n"
            + "    <div class=\"gacha-strip\">\n"
            + "      <button class=\"btn-gacha\" onclick=\"openGacha()\">&#127922; Lucky Draw</button>\n"
            + "      <button class=\"btn-hist\" onclick=\"openHistory()\">&#128344; History</button>\n"
            + "    </div>\n"
            + "    <div class=\"filter-bar\">\n"
            + "      <div class=\"filter-row\">\n"
            + "        <input type=\"text\" id=\"searchBox\" placeholder=\"Search UM spots...\" oninput=\"renderSpaces()\">\n"
            + "        <select id=\"typeFilter\" onchange=\"renderSpaces()\">\n"
            + "          <option value=\"ALL\">All</option>\n"
            + "          <option value=\"LIBRARY\">Library</option>\n"
            + "          <option value=\"DISCUSSION\">Discussion</option>\n"
            + "          <option value=\"CAFE\">Cafe</option>\n"
            + "        </select>\n"
            + "      </div>\n"
            + "      <div class=\"chk-row\">\n"
            + "        <label class=\"chk\"><input type=\"checkbox\" id=\"fWifi\" onchange=\"renderSpaces()\"> WiFi</label>\n"
            + "        <label class=\"chk\"><input type=\"checkbox\" id=\"fSockets\" onchange=\"renderSpaces()\"> Sockets</label>\n"
            + "        <label class=\"chk\"><input type=\"checkbox\" id=\"fAircon\" onchange=\"renderSpaces()\"> AC</label>\n"
            + "        <label class=\"chk\"><input type=\"checkbox\" id=\"fAvail\" onchange=\"renderSpaces()\"> Free</label>\n"
            + "      </div>\n"
            + "    </div>\n"
            + "    <div class=\"list-scroll\" id=\"spacesList\"></div>\n"
            + "  </aside>\n"
            + "\n"
            + "  <!-- Floating Window Introducing Selected Spot (with Reviews + Check In) -->\n"
            + "  <div class=\"spot-popover frosted\" id=\"spotPopover\">\n"
            + "    <div class=\"pop-head\">\n"
            + "      <div>\n"
            + "        <div class=\"pop-title\" id=\"popTitle\">Select a Spot</div>\n"
            + "        <div class=\"pop-meta\" id=\"popMeta\">Universiti Malaya</div>\n"
            + "      </div>\n"
            + "      <button class=\"btn-sm btn-out\" onclick=\"closePopover()\">&times;</button>\n"
            + "    </div>\n"
            + "    <div class=\"pop-stats\">\n"
            + "      <div><b id=\"popDist\">--</b><div style=\"font-size:0.72rem;color:var(--muted);\">Distance</div></div>\n"
            + "      <div><b id=\"popSeats\">--</b><div style=\"font-size:0.72rem;color:var(--muted);\">Free Seats</div></div>\n"
            + "      <div><b id=\"popRating\">--</b><div style=\"font-size:0.72rem;color:var(--muted);\">Rating</div></div>\n"
            + "    </div>\n"
            + "    <div class=\"pop-actions\">\n"
            + "      <button class=\"btn-lg btn-rev\" onclick=\"openSelectedReviews()\">Reviews</button>\n"
            + "      <button class=\"btn-lg btn-in\" onclick=\"checkInSelected()\">Check In Here</button>\n"
            + "    </div>\n"
            + "  </div>\n"
            + "\n"
            + "  <button class=\"admin-link\" onclick=\"openAdmin()\">&#9881; Admin</button>\n"
            + "</div>\n"
            + "\n"
            + "<!-- PAGE 3: Locked Checked-In Focus Page -->\n"
            + "<section id=\"pageCheckedIn\">\n"
            + "  <div class=\"focus-card frosted\">\n"
            + "    <img src=\"/assets/cover.jpg\" class=\"focus-cover\" alt=\"Study4UM\">\n"
            + "    <span class=\"focus-pill\">&#9989; Currently Checked In</span>\n"
            + "    <h2 id=\"ciName\" style=\"font-size:1.5rem;margin-bottom:4px;\">Study Spot</h2>\n"
            + "    <div id=\"ciLoc\" style=\"color:var(--muted);font-size:0.9rem;\">Location</div>\n"
            + "    <div class=\"focus-timer\" id=\"ciTimer\">00:00:00</div>\n"
            + "    <div class=\"focus-info\" id=\"ciDetails\">Focus session active. Check out when you leave to unlock the campus map.</div>\n"
            + "    <div style=\"display:flex;gap:10px;\">\n"
            + "      <button class=\"btn-lg btn-rev\" onclick=\"openCheckedInReviews()\">Reviews</button>\n"
            + "      <button class=\"btn-lg btn-in\" style=\"background:var(--full);\" onclick=\"checkOutLocked()\">Check Out &amp; Return to Map</button>\n"
            + "    </div>\n"
            + "  </div>\n"
            + "</section>\n"
            + "\n"
            + "<!-- Persistent Floating AI Chatbox (Visible on Map Page & Checked-In Page) -->\n"
            + "<aside class=\"float-chat frosted hidden\" id=\"floatChat\">\n"
            + "  <div class=\"chat-head\" onclick=\"toggleChat()\">\n"
            + "    <span>&#10024; AI Study Assistant</span>\n"
            + "    <span id=\"chatToggleTxt\" style=\"font-size:0.78rem;color:var(--accent);\">Minimize</span>\n"
            + "  </div>\n"
            + "  <div class=\"chat-msgs\" id=\"chatMsgs\">\n"
            + "    <div class=\"msg ai\">Hi! Ask me for study spot tips anytime, even while checked in.</div>\n"
            + "  </div>\n"
            + "  <div class=\"chips\">\n"
            + "    <button class=\"chip\" onclick=\"quickAsk('Quiet solo revision with sockets')\">Quiet + Sockets</button>\n"
            + "    <button class=\"chip\" onclick=\"quickAsk('Group discussion with whiteboard')\">Group Room</button>\n"
            + "    <button class=\"chip\" onclick=\"quickAsk('24-hour late night spot')\">24h Spot</button>\n"
            + "    <button class=\"chip\" onclick=\"quickAsk('Cafe with coffee and aircon')\">Study Cafe</button>\n"
            + "  </div>\n"
            + "  <div class=\"chat-foot\">\n"
            + "    <div class=\"chk-row\">\n"
            + "      <label class=\"chk\"><input type=\"checkbox\" id=\"aiWifi\" checked> WiFi</label>\n"
            + "      <label class=\"chk\"><input type=\"checkbox\" id=\"aiSockets\" checked> Sockets</label>\n"
            + "      <label class=\"chk\"><input type=\"checkbox\" id=\"aiAircon\"> AC</label>\n"
            + "    </div>\n"
            + "    <div class=\"send-row\">\n"
            + "      <input type=\"text\" id=\"aiGoal\" placeholder=\"Ask AI for a spot...\" onkeydown=\"if(event.key==='Enter') sendChat();\">\n"
            + "      <button class=\"btn-send\" onclick=\"sendChat()\">Send</button>\n"
            + "    </div>\n"
            + "  </div>\n"
            + "</aside>\n"
            + "\n"
            + "<div class=\"modal-bg\" id=\"gachaModal\"><div class=\"modal\">\n"
            + "  <div style=\"display:flex;justify-content:space-between;align-items:center;\"><h3>&#127922; Study Spot Lucky Draw</h3><button class=\"btn-sm btn-out\" onclick=\"closeModal('gachaModal')\">Close</button></div>\n"
            + "  <div class=\"gacha-card\" id=\"gachaResult\">Drawing...</div>\n"
            + "  <div style=\"display:flex;gap:10px;\"><button class=\"btn-lg btn-out\" onclick=\"spinGacha()\">Draw Again</button><button class=\"btn-lg btn-in\" onclick=\"gachaCheckIn()\">Go Here &amp; Check In</button></div>\n"
            + "</div></div>\n"
            + "\n"
            + "<div class=\"modal-bg\" id=\"histModal\"><div class=\"modal\">\n"
            + "  <div style=\"display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;\"><h3>&#128344; Check-In History</h3><button class=\"btn-sm btn-out\" onclick=\"closeModal('histModal')\">Close</button></div>\n"
            + "  <div id=\"histList\"></div>\n"
            + "</div></div>\n"
            + "\n"
            + "<div class=\"modal-bg\" id=\"revModal\"><div class=\"modal\">\n"
            + "  <div style=\"display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;\"><h3 id=\"revTitle\">Reviews</h3><button class=\"btn-sm btn-out\" onclick=\"closeModal('revModal')\">Close</button></div>\n"
            + "  <div id=\"revList\" style=\"margin-bottom:12px;\"></div>\n"
            + "  <div style=\"display:flex;flex-direction:column;gap:8px;\">\n"
            + "    <input type=\"text\" id=\"revMatric\" placeholder=\"Matric No (e.g. 23004512)\">\n"
            + "    <select id=\"revRating\"><option value=\"5\">5 Stars</option><option value=\"4\">4 Stars</option><option value=\"3\">3 Stars</option><option value=\"2\">2 Stars</option><option value=\"1\">1 Star</option></select>\n"
            + "    <textarea id=\"revComment\" rows=\"2\" placeholder=\"Share your experience...\"></textarea>\n"
            + "    <button class=\"btn-lg btn-in\" onclick=\"submitReview()\">Post Review</button>\n"
            + "  </div>\n"
            + "</div></div>\n"
            + "\n"
            + "<div class=\"modal-bg\" id=\"admModal\"><div class=\"modal\">\n"
            + "  <div style=\"display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;\"><h3>Admin Management</h3><button class=\"btn-sm btn-out\" onclick=\"closeModal('admModal')\">Close</button></div>\n"
            + "  <div style=\"display:flex;flex-direction:column;gap:8px;\">\n"
            + "    <input type=\"password\" id=\"admPass\" placeholder=\"Admin Password\">\n"
            + "    <select id=\"admType\"><option value=\"LIBRARY\">Library Zone</option><option value=\"DISCUSSION\">Discussion Room</option><option value=\"CAFE\">Cafe Study Spot</option></select>\n"
            + "    <input type=\"text\" id=\"admId\" placeholder=\"Space ID (e.g. SP21)\">\n"
            + "    <input type=\"text\" id=\"admName\" placeholder=\"Space Name\">\n"
            + "    <input type=\"text\" id=\"admLoc\" placeholder=\"Location\">\n"
            + "    <input type=\"number\" id=\"admCap\" placeholder=\"Capacity\" min=\"1\" max=\"1000\">\n"
            + "    <input type=\"text\" id=\"admExtra\" placeholder=\"24h/Projector (true/false) or Cafe Hours\">\n"
            + "    <div class=\"chk-row\"><label class=\"chk\"><input type=\"checkbox\" id=\"admWifi\" checked> WiFi</label><label class=\"chk\"><input type=\"checkbox\" id=\"admSockets\" checked> Sockets</label><label class=\"chk\"><input type=\"checkbox\" id=\"admAircon\" checked> AC</label></div>\n"
            + "    <div style=\"display:flex;gap:8px;flex-wrap:wrap;\"><button class=\"btn-sm btn-in\" onclick=\"adminAddSpace()\">Add Space</button><button class=\"btn-sm btn-out\" onclick=\"adminResetAll()\">Reset All</button><button class=\"btn-sm btn-rev\" onclick=\"loadReport()\">Report</button></div>\n"
            + "    <pre id=\"admReport\" style=\"display:none;\"></pre>\n"
            + "  </div>\n"
            + "</div></div>\n"
            + "<div class=\"toast\" id=\"toast\"></div>\n"
            + "\n"
            + "<script>\n"
            + "let allSpaces = [], activeSpaceId = '', selectedSpaceId = '', gachaSpace = null, hoveredSpace = null;\n"
            + "let checkedInId = localStorage.getItem('um_checked_in_id') || '';\n"
            + "let checkedInStart = parseInt(localStorage.getItem('um_checked_in_ts') || '0', 10);\n"
            + "let myLoc = { x: 49, y: 46, label: 'Central Library' };\n"
            + "let viewMode = 'iso', viewAngle = 0, mapZoom = 1.15, panX = 0, panY = 0;\n"
            + "let dragging = false, dragMoved = false, lastMouse = {x:0, y:0}, animTick = 0;\n"
            + "\n"
            + "const UM_COORDS = {\n"
            + "  'Central Library': {x:49, y:46}, 'Mercu Alam Bina': {x:33, y:46},\n"
            + "  'Perdanasiswa': {x:39, y:62}, 'Lingkungan Budi': {x:55, y:56},\n"
            + "  'FSKTM': {x:24, y:18}, 'KK12': {x:13, y:34},\n"
            + "  'Faculty of Law': {x:75, y:35}, 'Faculty of Arts & Social Sciences': {x:61, y:48},\n"
            + "  'Faculty of Engineering': {x:48, y:77}, 'Faculty of Medicine': {x:69, y:86}\n"
            + "};\n"
            + "function getSpaceCoord(s){\n"
            + "  const base = UM_COORDS[s.location] || {x:49, y:46};\n"
            + "  let h = 0; for(let i=0;i<s.id.length;i++) h += s.id.charCodeAt(i);\n"
            + "  const ang = (h % 8) * (Math.PI / 4);\n"
            + "  return { x: base.x + Math.cos(ang)*3.6, y: base.y + Math.sin(ang)*3.6 };\n"
            + "}\n"
            + "function calcMeters(s){ const c=getSpaceCoord(s); return Math.round(Math.hypot(c.x-myLoc.x, c.y-myLoc.y)*22); }\n"
            + "\n"
            + "/* Page Navigation */\n"
            + "function openLandingAI(){ document.getElementById('landChatBox').classList.add('open'); document.getElementById('landAiGoal').focus(); }\n"
            + "function enterMapPage(){\n"
            + "  if(checkedInId){ showCheckedInPage(); return; }\n"
            + "  document.getElementById('pageLanding').classList.add('hidden');\n"
            + "  document.getElementById('pageMap').classList.remove('hidden');\n"
            + "  const fc = document.getElementById('floatChat');\n"
            + "  fc.classList.remove('hidden');\n"
            + "  if(window.innerWidth <= 768){ fc.classList.add('minimized'); document.getElementById('chatToggleTxt').textContent='Open'; }\n"
            + "  drawMap();\n"
            + "}\n"
            + "function backToLanding(){\n"
            + "  document.getElementById('pageMap').classList.add('hidden');\n"
            + "  document.getElementById('floatChat').classList.add('hidden');\n"
            + "  document.getElementById('pageLanding').classList.remove('hidden');\n"
            + "}\n"
            + "function showCheckedInPage(){\n"
            + "  const sp = allSpaces.find(x=>x.id===checkedInId);\n"
            + "  if(!sp){ checkedInId=''; localStorage.removeItem('um_checked_in_id'); return; }\n"
            + "  document.getElementById('pageLanding').classList.add('hidden');\n"
            + "  document.getElementById('pageMap').classList.add('hidden');\n"
            + "  document.getElementById('pageCheckedIn').classList.add('open');\n"
            + "  document.getElementById('floatChat').classList.remove('hidden');\n"
            + "  document.getElementById('ciName').textContent = '[' + sp.id + '] ' + sp.name;\n"
            + "  document.getElementById('ciLoc').textContent = sp.location;\n"
            + "  document.getElementById('ciDetails').innerHTML = '<b>Available Seats:</b> ' + sp.availableSeats + ' / ' + sp.maxCapacity\n"
            + "    + '<br><b>Facilities:</b> WiFi: ' + (sp.wifi?'Yes':'No') + ' \u00B7 Sockets: ' + (sp.sockets?'Yes':'No') + ' \u00B7 Aircon: ' + (sp.aircon?'Yes':'No')\n"
            + "    + '<br><b>Status:</b> Map navigation is locked while you are studying here.';\n"
            + "}\n"
            + "\n"
            + "/* View Mode & Rotation */\n"
            + "function setViewMode(mode, btn){\n"
            + "  viewMode = mode;\n"
            + "  document.getElementById('tabIso').classList.toggle('active', mode==='iso');\n"
            + "  document.getElementById('tabTop').classList.toggle('active', mode==='top');\n"
            + "  drawMap();\n"
            + "}\n"
            + "function rotateView(){ viewAngle = (viewAngle + 1) % 4; drawMap(); }\n"
            + "\n"
            + "function iso(nx, ny, nz){\n"
            + "  const w = window.innerWidth, h = window.innerHeight;\n"
            + "  let x = (nx - 50)/50, y = (ny - 50)/50;\n"
            + "  if(viewAngle===1){ const t=x; x=-y; y=t; } else if(viewAngle===2){ x=-x; y=-y; } else if(viewAngle===3){ const t=x; x=y; y=-t; }\n"
            + "  const scale = Math.min(w, h) * 0.56 * mapZoom;\n"
            + "  if(viewMode === 'top'){\n"
            + "    return { x: w*0.52 + panX + x * scale * 0.85, y: h*0.50 + panY + y * scale * 0.85 };\n"
            + "  }\n"
            + "  return { x: w*0.52 + panX + (x - y)*scale, y: h*0.50 + panY + (x + y)*scale*0.48 - (nz||0)*mapZoom };\n"
            + "}\n"
            + "function poly(ctx, pts, fill, stroke, lw){\n"
            + "  ctx.beginPath(); pts.forEach((p,i)=> i===0 ? ctx.moveTo(p.x,p.y) : ctx.lineTo(p.x,p.y)); ctx.closePath();\n"
            + "  if(fill){ ctx.fillStyle=fill; ctx.fill(); }\n"
            + "  if(stroke){ ctx.strokeStyle=stroke; ctx.lineWidth=lw||0.8; ctx.stroke(); }\n"
            + "}\n"
            + "function drawAppleBlock(ctx, nx, ny, w, d, h, kind){\n"
            + "  const top = kind===2 ? '#FBF3E8' : (kind===1 ? '#FFFFFF' : '#F4F2EC');\n"
            + "  const left = kind===2 ? '#DFCBB2' : (kind===1 ? '#E0DDD3' : '#E7E4DC');\n"
            + "  const right = kind===2 ? '#CEB69A' : (kind===1 ? '#CFCBC0' : '#DBD8CE');\n"
            + "  const edge = kind===1 ? '#BEB9AD' : '#CFCAC0';\n"
            + "  if(viewMode === 'top'){\n"
            + "    poly(ctx,[iso(nx-w/2,ny-d/2,0),iso(nx+w/2,ny-d/2,0),iso(nx+w/2,ny+d/2,0),iso(nx-w/2,ny+d/2,0)],top,edge,0.9);\n"
            + "    if(w>=6) poly(ctx,[iso(nx-w/2+1,ny-d/2+1,0),iso(nx+w/2-1,ny-d/2+1,0),iso(nx+w/2-1,ny+d/2-1,0),iso(nx-w/2+1,ny+d/2-1,0)],'rgba(0,0,0,0.04)');\n"
            + "    return;\n"
            + "  }\n"
            + "  const s0=iso(nx-w/2+0.9,ny-d/2+0.9,0), s1=iso(nx+w/2+0.9,ny-d/2+0.9,0), s2=iso(nx+w/2+0.9,ny+d/2+0.9,0), s3=iso(nx-w/2+0.9,ny+d/2+0.9,0);\n"
            + "  poly(ctx,[s0,s1,s2,s3],'rgba(0,0,0,0.065)');\n"
            + "  const p0=iso(nx-w/2,ny-d/2,0), p1=iso(nx+w/2,ny-d/2,0), p2=iso(nx+w/2,ny+d/2,0), p3=iso(nx-w/2,ny+d/2,0);\n"
            + "  const t0=iso(nx-w/2,ny-d/2,h), t1=iso(nx+w/2,ny-d/2,h), t2=iso(nx+w/2,ny+d/2,h), t3=iso(nx-w/2,ny+d/2,h);\n"
            + "  poly(ctx,[p3,p2,t2,t3],left,edge,0.75);\n"
            + "  poly(ctx,[p2,p1,t1,t2],right,edge,0.75);\n"
            + "  // Glass window bands on landmark buildings\n"
            + "  if(h>=14){\n"
            + "    [0.35, 0.65].forEach(r=>{\n"
            + "      poly(ctx,[iso(nx-w/2,ny+d/2,h*r),iso(nx+w/2,ny+d/2,h*r),iso(nx+w/2,ny+d/2,h*(r+0.13)),iso(nx-w/2,ny+d/2,h*(r+0.13))],'rgba(120,165,195,0.32)');\n"
            + "      poly(ctx,[iso(nx+w/2,ny-d/2,h*r),iso(nx+w/2,ny+d/2,h*r),iso(nx+w/2,ny+d/2,h*(r+0.13)),iso(nx+w/2,ny-d/2,h*(r+0.13))],'rgba(100,145,175,0.24)');\n"
            + "    });\n"
            + "  }\n"
            + "  poly(ctx,[t0,t1,t2,t3],top,edge,0.85);\n"
            + "  // Architectural rooftop parapet / skylight\n"
            + "  if(w>=6){\n"
            + "    poly(ctx,[iso(nx-w/2+1,ny-d/2+1,h),iso(nx+w/2-1,ny-d/2+1,h),iso(nx+w/2-1,ny+d/2-1,h),iso(nx-w/2+1,ny+d/2-1,h)], kind===1 ? '#EBF1F6' : 'rgba(0,0,0,0.035)');\n"
            + "  }\n"
            + "  if(h>=20){\n"
            + "    poly(ctx,[iso(nx-w/4,ny-d/4,h+2.4),iso(nx+w/4,ny-d/4,h+2.4),iso(nx+w/4,ny+d/4,h+2.4),iso(nx-w/4,ny+d/4,h+2.4)],'#D9E8F5','#B5CDE0',0.8);\n"
            + "  }\n"
            + "}\n"
            + "function drawTree(ctx, nx, ny, sz){\n"
            + "  const b = iso(nx, ny, 0);\n"
            + "  ctx.beginPath(); ctx.ellipse(b.x+2*mapZoom, b.y+1.5*mapZoom, sz*0.58*mapZoom, (viewMode==='top'?sz*0.52:sz*0.28)*mapZoom, 0, 0, Math.PI*2);\n"
            + "  ctx.fillStyle='rgba(0,0,0,0.09)'; ctx.fill();\n"
            + "  const top = viewMode==='top' ? b : iso(nx, ny, sz*0.85);\n"
            + "  if(viewMode!=='top'){ ctx.strokeStyle='#8C7158'; ctx.lineWidth=Math.max(1.5,2*mapZoom); ctx.beginPath(); ctx.moveTo(b.x,b.y); ctx.lineTo(top.x,top.y); ctx.stroke(); }\n"
            + "  ctx.beginPath(); ctx.arc(top.x, top.y, sz*0.55*mapZoom, 0, Math.PI*2); ctx.fillStyle='#68A873'; ctx.fill();\n"
            + "  ctx.beginPath(); ctx.arc(top.x-1.5*mapZoom, top.y-1.5*mapZoom, sz*0.33*mapZoom, 0, Math.PI*2); ctx.fillStyle='#89C48E'; ctx.fill();\n"
            + "}\n"
            + "function drawBench(ctx, nx, ny){\n"
            + "  const p = iso(nx, ny, 1.5);\n"
            + "  ctx.fillStyle='#9C7A5B'; ctx.fillRect(p.x-4*mapZoom, p.y-1.5*mapZoom, 8*mapZoom, 2.8*mapZoom);\n"
            + "}\n"
            + "function drawCompass(ctx, w){\n"
            + "  const cx = w - 40, cy = 225, r = 22;\n"
            + "  ctx.save();\n"
            + "  ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI*2);\n"
            + "  ctx.fillStyle='rgba(255,255,255,0.84)'; ctx.fill();\n"
            + "  ctx.strokeStyle='rgba(60,60,67,0.16)'; ctx.lineWidth=1.2; ctx.stroke();\n"
            + "  const ang = -Math.PI/4 - viewAngle * (Math.PI/2);\n"
            + "  ctx.translate(cx, cy); ctx.rotate(ang);\n"
            + "  // Red North Needle\n"
            + "  ctx.beginPath(); ctx.moveTo(0, -14); ctx.lineTo(4.5, 0); ctx.lineTo(-4.5, 0); ctx.closePath();\n"
            + "  ctx.fillStyle='#FF3B30'; ctx.fill();\n"
            + "  // Grey South Needle\n"
            + "  ctx.beginPath(); ctx.moveTo(0, 14); ctx.lineTo(4.5, 0); ctx.lineTo(-4.5, 0); ctx.closePath();\n"
            + "  ctx.fillStyle='#AEAEB2'; ctx.fill();\n"
            + "  ctx.fillStyle='#1C1C1E'; ctx.font='800 9px -apple-system,sans-serif'; ctx.textAlign='center';\n"
            + "  ctx.fillText('N', 0, -15);\n"
            + "  ctx.restore();\n"
            + "}\n"
            + "function drawRoadLabel(ctx, x1, y1, x2, y2, text){\n"
            + "  const p1=iso(x1,y1,0), p2=iso(x2,y2,0);\n"
            + "  const mx=(p1.x+p2.x)/2, my=(p1.y+p2.y)/2;\n"
            + "  let ang = Math.atan2(p2.y-p1.y, p2.x-p1.x);\n"
            + "  if(ang > Math.PI/2 || ang < -Math.PI/2) ang += Math.PI;\n"
            + "  ctx.save(); ctx.translate(mx, my); ctx.rotate(ang);\n"
            + "  ctx.font = '700 ' + Math.round(9.5*Math.min(1.15,mapZoom)) + 'px -apple-system,sans-serif';\n"
            + "  ctx.textAlign = 'center'; ctx.textBaseline = 'middle';\n"
            + "  ctx.strokeStyle = 'rgba(255,255,255,0.9)'; ctx.lineWidth = 3; ctx.strokeText(text, 0, 0);\n"
            + "  ctx.fillStyle = '#6E6D68'; ctx.fillText(text, 0, 0);\n"
            + "  ctx.restore();\n"
            + "}\n"
            + "function drawAppleLabel(ctx, nx, ny, nz, text, iconCol, iconTxt){\n"
            + "  const p = iso(nx, ny, nz);\n"
            + "  ctx.beginPath(); ctx.arc(p.x, p.y, 10*mapZoom, 0, Math.PI*2); ctx.fillStyle=iconCol; ctx.fill();\n"
            + "  ctx.lineWidth=2; ctx.strokeStyle='#fff'; ctx.stroke();\n"
            + "  ctx.fillStyle='#fff'; ctx.font='700 '+Math.round(9*mapZoom)+'px sans-serif'; ctx.textAlign='center'; ctx.textBaseline='middle';\n"
            + "  ctx.fillText(iconTxt, p.x, p.y+0.5);\n"
            + "  ctx.font = '600 ' + Math.round(11*Math.min(1.2,mapZoom)) + 'px -apple-system,sans-serif';\n"
            + "  ctx.strokeStyle='rgba(255,255,255,0.95)'; ctx.lineWidth=3.5; ctx.strokeText(text, p.x, p.y + 18*mapZoom);\n"
            + "  ctx.fillStyle=iconCol; ctx.fillText(text, p.x, p.y + 18*mapZoom);\n"
            + "  ctx.textBaseline='alphabetic';\n"
            + "}\n"
            + "\n"
            + "function drawMap(){\n"
            + "  const canvas = document.getElementById('umMap');\n"
            + "  const dpr = window.devicePixelRatio || 1;\n"
            + "  const w = window.innerWidth, h = window.innerHeight;\n"
            + "  if(canvas.width !== Math.floor(w*dpr) || canvas.height !== Math.floor(h*dpr)){\n"
            + "    canvas.width = Math.floor(w*dpr); canvas.height = Math.floor(h*dpr);\n"
            + "  }\n"
            + "  const ctx = canvas.getContext('2d');\n"
            + "  ctx.setTransform(dpr,0,0,dpr,0,0);\n"
            + "  ctx.fillStyle = '#F2F1EC'; ctx.fillRect(0,0,w,h);\n"
            + "\n"
            + "  const parks = [[5,5,31,26],[64,54,82,73],[72,56,90,74],[35,38,63,64],[-15,40,4,70],[94,10,115,45]];\n"
            + "  parks.forEach(pk=> poly(ctx,[iso(pk[0],pk[1],0),iso(pk[2],pk[1],0),iso(pk[2],pk[3],0),iso(pk[0],pk[3],0)],'#D6EAD1'));\n"
            + "\n"
            + "  const lk = iso(68,63,0);\n"
            + "  ctx.beginPath(); ctx.ellipse(lk.x, lk.y, 45*mapZoom, (viewMode==='top'?36:22)*mapZoom, -0.2, 0, Math.PI*2);\n"
            + "  ctx.fillStyle='#A9D6F5'; ctx.fill(); ctx.strokeStyle='#8FC4EA'; ctx.lineWidth=1.5; ctx.stroke();\n"
            + "\n"
            + "  const fld = iso(81,66,0);\n"
            + "  ctx.beginPath(); ctx.ellipse(fld.x, fld.y, 26*mapZoom, (viewMode==='top'?22:14)*mapZoom, -0.35, 0, Math.PI*2);\n"
            + "  ctx.fillStyle='#E8B8A8'; ctx.fill();\n"
            + "  ctx.beginPath(); ctx.ellipse(fld.x, fld.y, 19*mapZoom, (viewMode==='top'?16:10)*mapZoom, -0.35, 0, Math.PI*2);\n"
            + "  ctx.fillStyle='#B9DFB4'; ctx.fill();\n"
            + "\n"
            + "  ctx.lineCap='round'; ctx.lineJoin='round';\n"
            + "  [[[-20,10],[120,10]], [[-20,96],[120,96]], [[96,-20],[96,120]]].forEach(r=>{\n"
            + "    ctx.strokeStyle='#C7D0DB'; ctx.lineWidth=16*mapZoom; ctx.beginPath();\n"
            + "    r.forEach((pt,i)=>{ const p=iso(pt[0],pt[1],0); if(i===0) ctx.moveTo(p.x,p.y); else ctx.lineTo(p.x,p.y); });\n"
            + "    ctx.stroke(); ctx.strokeStyle='#D9E0E8'; ctx.lineWidth=12*mapZoom; ctx.stroke();\n"
            + "  });\n"
            + "  [\n"
            + "    [[13,34],[24,18],[49,33],[75,35],[61,55],[48,77],[69,86]],\n"
            + "    [[33,46],[49,46],[61,48]], [[24,18],[33,46],[39,62],[48,77]],\n"
            + "    [[49,33],[49,10]], [[69,86],[86,92]], [[13,34],[-10,48]], [[75,35],[96,35]]\n"
            + "  ].forEach(r=>{\n"
            + "    ctx.strokeStyle='#DAD8D0'; ctx.lineWidth=12*mapZoom; ctx.beginPath();\n"
            + "    r.forEach((pt,i)=>{ const p=iso(pt[0],pt[1],0); if(i===0) ctx.moveTo(p.x,p.y); else ctx.lineTo(p.x,p.y); });\n"
            + "    ctx.stroke(); ctx.strokeStyle='#FFFFFF'; ctx.lineWidth=9*mapZoom; ctx.stroke();\n"
            + "  });\n"
            + "\n"
            + "  drawRoadLabel(ctx, 24, 18, 49, 33, 'LINGKARAN BUDI');\n"
            + "  drawRoadLabel(ctx, 49, 33, 75, 35, 'JALAN ILMU');\n"
            + "  drawRoadLabel(ctx, 39, 62, 48, 77, 'JALAN UNIVERSITI');\n"
            + "  drawRoadLabel(ctx, 20, 96, 70, 96, 'FEDERAL HWY');\n"
            + "\n"
            + "  // Tasik Varsiti subtle water ripple + wooden pier\n"
            + "  const rip = (7 + (animTick % 22)) * mapZoom;\n"
            + "  ctx.beginPath(); ctx.ellipse(lk.x, lk.y, rip, rip*0.48, 0, 0, Math.PI*2);\n"
            + "  ctx.strokeStyle='rgba(255,255,255,0.55)'; ctx.lineWidth=1.3; ctx.stroke();\n"
            + "  poly(ctx,[iso(62,62,0.8),iso(66,62,0.8),iso(66,65,0.8),iso(62,65,0.8)],'#C59B6D','#9C744A',0.9);\n"
            + "\n"
            + "  // Benches along Plaza & Lake\n"
            + "  [[44,53],[57,59],[63,58],[37,51],[53,42]].forEach(b=> drawBench(ctx, b[0], b[1]));\n"
            + "\n"
            + "  // Depth-sorted Buildings & Trees\n"
            + "  const items = [\n"
            + "    [-12,18,8,6,9,0],[-10,32,7,6,11,0],[-8,78,9,6,10,0],[12,-8,8,5,10,0],[34,-7,9,5,12,0],\n"
            + "    [58,-8,10,5,11,0],[80,-6,8,5,10,0],[105,22,8,7,13,0],[104,52,8,7,11,0],[104,76,9,6,12,0],\n"
            + "    [15,105,9,6,10,0],[44,104,10,6,12,0],[76,105,9,6,11,0],\n"
            + "    [24,18,8,7,18,1],[38,15,8,5,10,0],[58,17,7,5,11,0],[13,34,7,6,15,2],[14,52,7,6,12,2],\n"
            + "    [41,28,7,5,11,0],[61,33,9,7,21,1],[75,35,8,6,16,1],[84,22,7,5,11,0],\n"
            + "    [33,46,7,6,15,1],[49,46,10,8,26,1],[61,48,7,6,15,1],[24,61,6,5,10,0],\n"
            + "    [39,62,8,6,16,1],[53,60,7,5,13,0],[83,53,7,5,12,0],[34,77,7,5,11,0],\n"
            + "    [48,77,9,7,18,1],[69,86,10,7,21,1],[85,82,7,6,14,0]\n"
            + "  ].map(b=>({t:'b',x:b[0],y:b[1],w:b[2],d:b[3],h:b[4],k:b[5]}));\n"
            + "  [[9,14,8],[15,16,9],[19,10,8],[27,10,7],[11,22,8],[8,27,7],[9,42,7],[19,42,8],[28,36,7],\n"
            + "   [32,25,8],[49,24,7],[68,24,8],[78,26,7],[88,38,8],[88,46,7],[20,72,8],[27,85,7],[42,88,8],\n"
            + "   [58,76,7],[75,74,8],[65,54,6],[74,56,7],[60,67,7],[46,101,8],[-4,8,8],[-8,38,8],[98,46,8]]\n"
            + "  .forEach(tr=> items.push({t:'tr',x:tr[0],y:tr[1],sz:tr[2]}));\n"
            + "  items.sort((a,b)=> (iso(a.x,a.y,0).y) - (iso(b.x,b.y,0).y));\n"
            + "  items.forEach(it=> it.t==='b' ? drawAppleBlock(ctx,it.x,it.y,it.w,it.d,it.h,it.k) : drawTree(ctx,it.x,it.y,it.sz));\n"
            + "\n"
            + "  // Animated UM Shuttle Bus on Lingkaran Budi\n"
            + "  const bt = (animTick % 120) / 120;\n"
            + "  const bp = iso(24 + bt*25, 18 + bt*15, 2.5);\n"
            + "  ctx.fillStyle='#EAB308'; ctx.fillRect(bp.x-6*mapZoom, bp.y-3*mapZoom, 12*mapZoom, 5*mapZoom);\n"
            + "  ctx.fillStyle='#FEF08A'; ctx.fillRect(bp.x-5*mapZoom, bp.y-5*mapZoom, 10*mapZoom, 2.5*mapZoom);\n"
            + "\n"
            + "  drawAppleLabel(ctx, 18, 13, 6, 'Rimba Ilmu Park', '#2E9E4B', 'T');\n"
            + "  drawAppleLabel(ctx, 49, 46, 26, 'UM Central Library', '#007AFF', 'L');\n"
            + "  drawAppleLabel(ctx, 61, 33, 21, 'DTC Hall', '#AF52DE', 'D');\n"
            + "  drawAppleLabel(ctx, 24, 18, 18, 'FSKTM', '#007AFF', 'F');\n"
            + "  drawAppleLabel(ctx, 13, 34, 15, 'KK12', '#FF9500', 'K');\n"
            + "  drawAppleLabel(ctx, 39, 62, 16, 'Perdanasiswa', '#FF9500', 'P');\n"
            + "  drawAppleLabel(ctx, 75, 35, 16, 'Faculty of Law', '#007AFF', 'L');\n"
            + "  drawAppleLabel(ctx, 48, 77, 18, 'Engineering', '#007AFF', 'E');\n"
            + "  drawAppleLabel(ctx, 69, 86, 21, 'Medicine', '#FF3B30', 'M');\n"
            + "\n"
            + "  const sel = allSpaces.find(s=>s.id===selectedSpaceId);\n"
            + "  if(sel){\n"
            + "    const sc = getSpaceCoord(sel);\n"
            + "    const pMe = iso(myLoc.x, myLoc.y, 4), pDst = iso(sc.x, sc.y, 12);\n"
            + "    ctx.strokeStyle='rgba(0,122,255,0.28)'; ctx.lineWidth=11*mapZoom; ctx.beginPath(); ctx.moveTo(pMe.x,pMe.y); ctx.lineTo(pDst.x,pDst.y); ctx.stroke();\n"
            + "    ctx.strokeStyle='#007AFF'; ctx.lineWidth=5.5*mapZoom; ctx.stroke();\n"
            + "  }\n"
            + "\n"
            + "  allSpaces.forEach(s=>{\n"
            + "    const c=getSpaceCoord(s), p=iso(c.x, c.y, 12);\n"
            + "    const col = s.occupancyPct>=90 ? '#FF3B30' : (s.occupancyPct>=70 ? '#FF9500' : '#34C759');\n"
            + "    const isSel = s.id===selectedSpaceId || (hoveredSpace && hoveredSpace.id===s.id);\n"
            + "    if(isSel){ ctx.beginPath(); ctx.arc(p.x,p.y,13*mapZoom,0,Math.PI*2); ctx.fillStyle='rgba(0,122,255,0.24)'; ctx.fill(); }\n"
            + "    ctx.beginPath(); ctx.arc(p.x,p.y,(isSel?7.5:5.5)*mapZoom,0,Math.PI*2); ctx.fillStyle=col; ctx.fill();\n"
            + "    ctx.lineWidth=2; ctx.strokeStyle='#fff'; ctx.stroke();\n"
            + "  });\n"
            + "\n"
            + "  const me = iso(myLoc.x, myLoc.y, 16);\n"
            + "  ctx.beginPath(); ctx.arc(me.x,me.y,14*mapZoom,0,Math.PI*2); ctx.fillStyle='rgba(0,122,255,0.22)'; ctx.fill();\n"
            + "  ctx.beginPath(); ctx.arc(me.x,me.y,8*mapZoom,0,Math.PI*2); ctx.fillStyle='#007AFF'; ctx.fill();\n"
            + "  ctx.lineWidth=2.5; ctx.strokeStyle='#fff'; ctx.stroke();\n"
            + "  drawCompass(ctx, w);\n"
            + "}\n"
            + "\n"
            + "function handleMapTap(cx, cy, hitR){\n"
            + "  let hit=null; allSpaces.forEach(s=>{ const p=iso(getSpaceCoord(s).x,getSpaceCoord(s).y,12); if(Math.hypot(cx-p.x,cy-p.y)<hitR*mapZoom) hit=s; });\n"
            + "  if(hit){ selectSpace(hit.id); return; }\n"
            + "  const w=window.innerWidth, h=window.innerHeight, scale=Math.min(w,h)*0.56*mapZoom;\n"
            + "  let x, y;\n"
            + "  if(viewMode==='top'){ x=(cx-(w*0.52+panX))/(scale*0.85); y=(cy-(h*0.50+panY))/(scale*0.85); }\n"
            + "  else { const rx=(cx-(w*0.52+panX))/scale, ry=(cy-(h*0.50+panY))/(scale*0.48); x=(rx+ry)/2; y=(ry-rx)/2; }\n"
            + "  if(viewAngle===1){ const t=x; x=y; y=-t; } else if(viewAngle===2){ x=-x; y=-y; } else if(viewAngle===3){ const t=x; x=-y; y=t; }\n"
            + "  const nx=Math.max(4,Math.min(92,x*50+50)), ny=Math.max(4,Math.min(92,y*50+50));\n"
            + "  myLoc={x:nx,y:ny,label:'Map Pin ('+Math.round(nx)+','+Math.round(ny)+')'};\n"
            + "  document.getElementById('myLocLabel').textContent='\uD83D\uDCCD '+myLoc.label;\n"
            + "  document.querySelectorAll('.preset-row .pill-btn').forEach(b=>b.classList.remove('active'));\n"
            + "  drawMap(); renderSpaces();\n"
            + "}\n"
            + "const mapEl = document.getElementById('umMap');\n"
            + "mapEl.addEventListener('mousedown', (e)=>{ dragging=true; dragMoved=false; lastMouse={x:e.clientX,y:e.clientY}; });\n"
            + "window.addEventListener('mousemove', (e)=>{\n"
            + "  if(dragging){ const dx=e.clientX-lastMouse.x, dy=e.clientY-lastMouse.y; if(Math.hypot(dx,dy)>3) dragMoved=true; panX+=dx; panY+=dy; lastMouse={x:e.clientX,y:e.clientY}; drawMap(); return; }\n"
            + "  if(e.target===mapEl){\n"
            + "    let found=null; allSpaces.forEach(s=>{ const p=iso(getSpaceCoord(s).x,getSpaceCoord(s).y,12); if(Math.hypot(e.clientX-p.x,e.clientY-p.y)<13*mapZoom) found=s; });\n"
            + "    if(found!==hoveredSpace){ hoveredSpace=found; mapEl.style.cursor=found?'pointer':'grab'; drawMap(); }\n"
            + "  }\n"
            + "});\n"
            + "window.addEventListener('mouseup', (e)=>{ if(dragging && !dragMoved && e.target===mapEl) handleMapTap(e.clientX, e.clientY, 13); dragging=false; });\n"
            + "let lastPinchDist = 0, touchStartPos = {x:0, y:0};\n"
            + "mapEl.addEventListener('touchstart', (e)=>{\n"
            + "  if(e.touches.length===1){ dragging=true; dragMoved=false; lastMouse={x:e.touches[0].clientX,y:e.touches[0].clientY}; touchStartPos={...lastMouse}; }\n"
            + "  else if(e.touches.length===2){ dragging=false; lastPinchDist=Math.hypot(e.touches[0].clientX-e.touches[1].clientX, e.touches[0].clientY-e.touches[1].clientY); }\n"
            + "}, {passive:false});\n"
            + "mapEl.addEventListener('touchmove', (e)=>{\n"
            + "  e.preventDefault();\n"
            + "  if(e.touches.length===1 && dragging){\n"
            + "    const cx=e.touches[0].clientX, cy=e.touches[0].clientY;\n"
            + "    if(Math.hypot(cx-touchStartPos.x, cy-touchStartPos.y)>6) dragMoved=true;\n"
            + "    panX+=cx-lastMouse.x; panY+=cy-lastMouse.y; lastMouse={x:cx,y:cy}; drawMap();\n"
            + "  } else if(e.touches.length===2){\n"
            + "    const d=Math.hypot(e.touches[0].clientX-e.touches[1].clientX, e.touches[0].clientY-e.touches[1].clientY);\n"
            + "    if(lastPinchDist>0){ zoomMap(d/lastPinchDist); } lastPinchDist=d;\n"
            + "  }\n"
            + "}, {passive:false});\n"
            + "mapEl.addEventListener('touchend', (e)=>{\n"
            + "  if(dragging && !dragMoved && e.changedTouches.length===1){ handleMapTap(e.changedTouches[0].clientX, e.changedTouches[0].clientY, 24); }\n"
            + "  if(e.touches.length<2) lastPinchDist=0;\n"
            + "  if(e.touches.length===0) dragging=false;\n"
            + "});\n"
            + "mapEl.addEventListener('wheel',(e)=>{ e.preventDefault(); zoomMap(e.deltaY<0?1.08:0.92); },{passive:false});\n"
            + "function zoomMap(f){ mapZoom=Math.max(0.68,Math.min(2.3,mapZoom*f)); drawMap(); }\n"
            + "function resetView(){ panX=0; panY=0; mapZoom=1.15; viewAngle=0; drawMap(); }\n"
            + "function setMyLoc(x,y,label,btn){ myLoc={x,y,label}; document.getElementById('myLocLabel').textContent='\uD83D\uDCCD '+label; document.querySelectorAll('.preset-row .pill-btn').forEach(b=>b.classList.remove('active')); if(btn) btn.classList.add('active'); drawMap(); renderSpaces(); }\n"
            + "function toggleChat(){ const el=document.getElementById('floatChat'); el.classList.toggle('minimized'); document.getElementById('chatToggleTxt').textContent=el.classList.contains('minimized')?'Open':'Minimize'; }\n"
            + "function toast(msg){ const t=document.getElementById('toast'); t.textContent=msg; t.style.display='block'; setTimeout(()=>t.style.display='none',2800); }\n"
            + "function closeModal(id){ document.getElementById(id).style.display='none'; }\n"
            + "function openAdmin(){ document.getElementById('admModal').style.display='flex'; }\n"
            + "\n"
            + "function selectSpace(id){\n"
            + "  selectedSpaceId = id;\n"
            + "  const sp = allSpaces.find(s=>s.id===id);\n"
            + "  if(sp){\n"
            + "    const d = calcMeters(sp);\n"
            + "    document.getElementById('popTitle').textContent = '[' + sp.id + '] ' + sp.name;\n"
            + "    document.getElementById('popMeta').textContent = sp.location + ' \u00B7 WiFi:' + (sp.wifi?'Y':'N') + ' \u00B7 Sockets:' + (sp.sockets?'Y':'N') + ' \u00B7 AC:' + (sp.aircon?'Y':'N');\n"
            + "    document.getElementById('popDist').textContent = d + 'm';\n"
            + "    document.getElementById('popSeats').textContent = sp.availableSeats + '/' + sp.maxCapacity;\n"
            + "    document.getElementById('popRating').textContent = sp.avgRating > 0 ? (sp.avgRating + '/5') : 'New';\n"
            + "    document.getElementById('spotPopover').classList.add('open');\n"
            + "  }\n"
            + "  drawMap(); renderSpaces();\n"
            + "}\n"
            + "function closePopover(){ document.getElementById('spotPopover').classList.remove('open'); selectedSpaceId=''; drawMap(); renderSpaces(); }\n"
            + "function openSelectedReviews(){ const s=allSpaces.find(x=>x.id===selectedSpaceId); if(s) openReviews(s.id, s.name); }\n"
            + "function openCheckedInReviews(){ const s=allSpaces.find(x=>x.id===checkedInId); if(s) openReviews(s.id, s.name); }\n"
            + "async function checkInSelected(){ if(selectedSpaceId) await checkSeat(selectedSpaceId, true); }\n"
            + "async function checkOutLocked(){ if(checkedInId) await checkSeat(checkedInId, false); }\n"
            + "\n"
            + "async function loadSpaces(){\n"
            + "  const res=await fetch('/api/spaces'); allSpaces=await res.json();\n"
            + "  let cap=0, free=0; allSpaces.forEach(s=>{ cap+=s.maxCapacity; free+=s.availableSeats; });\n"
            + "  document.getElementById('kpiSpaces').textContent=allSpaces.length + ' spots';\n"
            + "  document.getElementById('kpiFree').textContent=free+'/'+cap;\n"
            + "  if(checkedInId){ showCheckedInPage(); }\n"
            + "  else { drawMap(); renderSpaces(); if(selectedSpaceId) selectSpace(selectedSpaceId); }\n"
            + "}\n"
            + "function renderSpaces(){\n"
            + "  const q=document.getElementById('searchBox').value.toLowerCase(), tp=document.getElementById('typeFilter').value;\n"
            + "  const w=document.getElementById('fWifi').checked, sk=document.getElementById('fSockets').checked, ac=document.getElementById('fAircon').checked, av=document.getElementById('fAvail').checked;\n"
            + "  const list=document.getElementById('spacesList'); list.innerHTML='';\n"
            + "  const filtered=allSpaces.filter(s=>{\n"
            + "    if(q && !s.name.toLowerCase().includes(q) && !s.location.toLowerCase().includes(q) && !s.id.toLowerCase().includes(q)) return false;\n"
            + "    if(tp!=='ALL' && s.category!==tp) return false;\n"
            + "    if(w && !s.wifi) return false; if(sk && !s.sockets) return false; if(ac && !s.aircon) return false; if(av && s.availableSeats<=0) return false;\n"
            + "    return true;\n"
            + "  }).map(s=>({...s, distM:calcMeters(s)})).sort((a,b)=>a.distM-b.distM);\n"
            + "  if(filtered.length===0){ list.innerHTML='<div class=\"space-item\">No matching spots.</div>'; return; }\n"
            + "  filtered.forEach(s=>{\n"
            + "    const cls=s.occupancyPct>=90?'full':(s.occupancyPct>=70?'warn':'');\n"
            + "    const item=document.createElement('div'); item.className='space-item'+(s.id===selectedSpaceId?' highlight':'');\n"
            + "    item.onclick=()=> selectSpace(s.id);\n"
            + "    item.innerHTML=`<div class=\"item-top\"><span class=\"item-title\">[${s.id}] ${s.name}</span><span class=\"dist-tag\">${s.distM}m</span></div>`\n"
            + "      + `<div class=\"item-meta\">${s.location} \u00B7 WiFi:${s.wifi?'Y':'N'} \u00B7 Sockets:${s.sockets?'Y':'N'} \u00B7 AC:${s.aircon?'Y':'N'}</div>`\n"
            + "      + `<div class=\"seat-bar\"><div class=\"bar-bg\"><div class=\"bar-fill ${cls}\" style=\"width:${Math.min(100,s.occupancyPct)}%\"></div></div><span><b>${s.availableSeats}</b>/${s.maxCapacity}</span></div>`;\n"
            + "    list.appendChild(item);\n"
            + "  });\n"
            + "}\n"
            + "async function checkSeat(id,isIn){\n"
            + "  const res=await fetch((isIn?'/api/checkin':'/api/checkout')+'?id='+encodeURIComponent(id),{method:'POST'});\n"
            + "  const d=await res.json(); toast(d.message);\n"
            + "  if(d.ok){\n"
            + "    if(isIn){\n"
            + "      checkedInId = id; checkedInStart = Date.now();\n"
            + "      localStorage.setItem('um_checked_in_id', id);\n"
            + "      localStorage.setItem('um_checked_in_ts', String(checkedInStart));\n"
            + "      document.getElementById('spotPopover').classList.remove('open');\n"
            + "      await loadSpaces();\n"
            + "    } else {\n"
            + "      checkedInId = ''; localStorage.removeItem('um_checked_in_id'); localStorage.removeItem('um_checked_in_ts');\n"
            + "      document.getElementById('pageCheckedIn').classList.remove('open');\n"
            + "      document.getElementById('pageMap').classList.remove('hidden');\n"
            + "      await loadSpaces();\n"
            + "    }\n"
            + "  }\n"
            + "}\n"
            + "function openGacha(){ document.getElementById('gachaModal').style.display='flex'; spinGacha(); }\n"
            + "function spinGacha(){\n"
            + "  const pool=allSpaces.filter(s=>s.availableSeats>0), box=document.getElementById('gachaResult');\n"
            + "  if(pool.length===0){ box.textContent='All spots are full!'; return; }\n"
            + "  let ticks=0; const timer=setInterval(()=>{\n"
            + "    const pick=pool[Math.floor(Math.random()*pool.length)];\n"
            + "    box.innerHTML=`<div style=\"font-weight:700;font-size:1.1rem;\">[${pick.id}] ${pick.name}</div>`;\n"
            + "    if(++ticks>=10){ clearInterval(timer); gachaSpace=pick; selectSpace(pick.id); box.innerHTML=`<div style=\"font-size:0.78rem;color:#007AFF;font-weight:700;\">&#10024; TODAY'S SPOT</div><div style=\"font-size:1.15rem;font-weight:700;margin:6px 0;\">[${pick.id}] ${pick.name}</div><div style=\"font-size:0.85rem;color:var(--muted);\">${pick.location} \u00B7 ${calcMeters(pick)}m \u00B7 ${pick.availableSeats} free</div>`; }\n"
            + "  },70);\n"
            + "}\n"
            + "async function gachaCheckIn(){ if(!gachaSpace) return; closeModal('gachaModal'); await checkSeat(gachaSpace.id,true); }\n"
            + "async function openHistory(){ document.getElementById('histModal').style.display='flex'; const res=await fetch('/api/history'); const rows=await res.json(); const box=document.getElementById('histList'); box.innerHTML=rows.length?rows.map(r=>`<div style=\"padding:8px 0;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;\"><div><b>[${r.spaceId}] ${r.name}</b><div style=\"font-size:0.8rem;color:var(--muted);\">${r.location} \u00B7 ${r.time}</div></div><span class=\"dist-tag\">${r.action}</span></div>`).join(''):'<p style=\"color:var(--muted);\">No check-ins yet.</p>'; }\n"
            + "async function openReviews(id,name){ activeSpaceId=id; document.getElementById('revTitle').textContent='Reviews: '+name; document.getElementById('revModal').style.display='flex'; const res=await fetch('/api/reviews?spaceId='+encodeURIComponent(id)); const list=await res.json(); document.getElementById('revList').innerHTML=list.length?list.map(r=>`<div style=\"padding:8px 0;border-bottom:1px solid var(--border);\"><b>${r.rating}/5</b> by ${r.matricNo}<div style=\"color:var(--muted);font-size:0.85rem;\">${r.comment}</div></div>`).join(''):'<p style=\"color:var(--muted);\">No reviews yet.</p>'; }\n"
            + "async function submitReview(){ const b=new URLSearchParams({spaceId:activeSpaceId,matricNo:document.getElementById('revMatric').value,rating:document.getElementById('revRating').value,comment:document.getElementById('revComment').value}); const res=await fetch('/api/reviews',{method:'POST',body:b.toString()}); const d=await res.json(); toast(d.message); if(d.ok){ document.getElementById('revComment').value=''; openReviews(activeSpaceId,activeSpaceId); loadSpaces(); } }\n"
            + "function appendToBox(boxId,role,text){ const box=document.getElementById(boxId); const div=document.createElement('div'); div.className='msg '+role; div.textContent=text; box.appendChild(div); box.scrollTop=box.scrollHeight; return div; }\n"
            + "function quickAsk(t){ document.getElementById('aiGoal').value=t; sendChat(); }\n"
            + "function landQuickAsk(t){ document.getElementById('landAiGoal').value=t; sendLandChat(); }\n"
            + "async function sendLandChat(){ const inp=document.getElementById('landAiGoal'); const g=inp.value.trim(); if(!g) return; appendToBox('landChatMsgs','user',g); inp.value=''; const th=appendToBox('landChatMsgs','ai','Thinking...'); const b=new URLSearchParams({goal:g,wifi:'true',sockets:'true',aircon:'false'}); const res=await fetch('/api/recommend',{method:'POST',body:b.toString()}); const d=await res.json(); th.textContent=d.recommendation; }\n"
            + "async function sendChat(){ const inp=document.getElementById('aiGoal'); const g=inp.value.trim(); if(!g) return; appendToBox('chatMsgs','user',g); inp.value=''; const th=appendToBox('chatMsgs','ai','Finding best UM spots near '+myLoc.label+'...'); const b=new URLSearchParams({goal:g+' (Near '+myLoc.label+')',wifi:document.getElementById('aiWifi').checked,sockets:document.getElementById('aiSockets').checked,aircon:document.getElementById('aiAircon').checked}); const res=await fetch('/api/recommend',{method:'POST',body:b.toString()}); const d=await res.json(); th.textContent=d.recommendation; }\n"
            + "async function adminAddSpace(){ const b=new URLSearchParams({adminPass:document.getElementById('admPass').value,type:document.getElementById('admType').value,id:document.getElementById('admId').value,name:document.getElementById('admName').value,location:document.getElementById('admLoc').value,capacity:document.getElementById('admCap').value,extra:document.getElementById('admExtra').value,wifi:document.getElementById('admWifi').checked,sockets:document.getElementById('admSockets').checked,aircon:document.getElementById('admAircon').checked}); const res=await fetch('/api/admin/add',{method:'POST',body:b.toString()}); const d=await res.json(); toast(d.message); if(d.ok) loadSpaces(); }\n"
            + "async function adminResetAll(){ const b=new URLSearchParams({adminPass:document.getElementById('admPass').value}); const res=await fetch('/api/admin/reset',{method:'POST',body:b.toString()}); const d=await res.json(); toast(d.message); if(d.ok) loadSpaces(); }\n"
            + "async function loadReport(){ const res=await fetch('/api/admin/report'); const p=document.getElementById('admReport'); p.style.display='block'; p.textContent=await res.text(); }\n"
            + "\n"
            + "setInterval(()=>{\n"
            + "  animTick++;\n"
            + "  if(!document.getElementById('pageMap').classList.contains('hidden')) drawMap();\n"
            + "  if(checkedInId && checkedInStart){\n"
            + "    const sec = Math.max(0, Math.floor((Date.now() - checkedInStart)/1000));\n"
            + "    const hh = String(Math.floor(sec/3600)).padStart(2,'0');\n"
            + "    const mm = String(Math.floor((sec%3600)/60)).padStart(2,'0');\n"
            + "    const ss = String(sec%60).padStart(2,'0');\n"
            + "    document.getElementById('ciTimer').textContent = hh + ':' + mm + ':' + ss;\n"
            + "  }\n"
            + "}, 1000);\n"
            + "window.addEventListener('resize', drawMap);\n"
            + "loadSpaces();\n"
            + "</script>\n"
            + "</body>\n"
            + "</html>";
    }
}
