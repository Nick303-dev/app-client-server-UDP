import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Client console per download MP3
 * Funzionalità:
 * - Visualizza lista file disponibili
 * - Download singolo file
 * - Download multiplo
 * - Scelta directory di salvataggio
 */
public class MP3Client {

    private static final String SERVER_HOST = "localhost";
    private static final int SERVER_PORT = 9876;
    private static final int DIMENSIONI_BUFFER = 65000;
    private static final int TIMEOUT = 10000;

    private DatagramSocket socket;
    private String downloadDirectory = "./downloads/";
    private List<FileInfo> fileList;

    public MP3Client() throws SocketException {
        socket = new DatagramSocket();
        socket.setSoTimeout(TIMEOUT);
        fileList = new ArrayList<>();

        // Crea directory download
        new File(downloadDirectory).mkdirs();
    }

    public void start() {
        Scanner scanner = new Scanner(System.in);

        System.out.println("\n╔════════════════════════════════════════╗");
        System.out.println("║     CLIENT DOWNLOAD MP3 - v1.0       ║");
        System.out.println("╚════════════════════════════════════════╝");
        System.out.println("\nConnessione al server " + SERVER_HOST + ":" + SERVER_PORT);
        System.out.println("Directory download: " + new File(downloadDirectory).getAbsolutePath());

        boolean running = true;

        while (running) {
            printMenu();
            System.out.print("\nScelta: ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    listFiles();
                    break;
                case "2":
                    downloadSingleFile(scanner);
                    break;
                case "3":
                    downloadMultipleFiles(scanner);
                    break;
                case "4":
                    downloadAllFiles();
                    break;
                case "5":
                    changeDownloadDirectory(scanner);
                    break;
                case "6":
                    showStatistics();
                    break;
                case "0":
                    running = false;
                    System.out.println("\nArrivederci!");
                    break;
                default:
                    System.out.println("Scelta non valida!");
            }
        }

        scanner.close();
        socket.close();
    }

    private void printMenu() {
        System.out.println("\n" + "=".repeat(45));
        System.out.println("MENU PRINCIPALE");
        System.out.println("=".repeat(45));
        System.out.println("1. Visualizza file disponibili");
        System.out.println("2. Download singolo file");
        System.out.println("3. Download multiplo (scegli numeri)");
        System.out.println("4. Download tutti i file");
        System.out.println("5. Cambia directory download");
        System.out.println("6. Mostra statistiche");
        System.out.println("0. Esci");
        System.out.println("=".repeat(45));
    }

    private void listFiles() {
        try {
            System.out.println("\n Richiesta lista file al server...");

            String response = sendRequest("LIST");

            if (response.startsWith("LIST:")) {
                parseFileList(response.substring(5));

                if (fileList.isEmpty()) {
                    System.out.println("Nessun file disponibile sul server.");
                } else {
                    System.out.println("\n FILE MP3 DISPONIBILI:");
                    System.out.println("-".repeat(60));
                    System.out.printf("%-5s %-40s %10s%n", "N.", "Nome File", "Dimensione");
                    System.out.println("-".repeat(60));

                    for (int i = 0; i < fileList.size(); i++) {
                        FileInfo file = fileList.get(i);
                        System.out.printf("%-5d %-40s %10s%n",
                                (i + 1), file.name, formatSize(file.size));
                    }
                    System.out.println("-".repeat(60));
                    System.out.println("Totale: " + fileList.size() + " file");
                }
            } else {
                System.out.println("X Errore nella risposta del server");
            }

        } catch (IOException e) {
            System.out.println("X Errore di connessione: " + e.getMessage());
        }
    }

    private void downloadSingleFile(Scanner scanner) {
        if (fileList.isEmpty()) {
            System.out.println("\n! Carica prima la lista file (opzione 1)");
            return;
        }

        System.out.print("\nInserisci il numero del file da scaricare (1-" +
                fileList.size() + "): ");

        try {
            int num = Integer.parseInt(scanner.nextLine().trim());

            if (num < 1 || num > fileList.size()) {
                System.out.println("X Numero non valido!");
                return;
            }

            FileInfo file = fileList.get(num - 1);
            downloadFile(file.name);

        } catch (NumberFormatException e) {
            System.out.println("X Inserisci un numero valido!");
        }
    }

    private void downloadMultipleFiles(Scanner scanner) {
        if (fileList.isEmpty()) {
            System.out.println("\n! Carica prima la lista file (opzione 1)");
            return;
        }

        System.out.println("\n! Inserisci i numeri dei file separati da virgola");
        System.out.print("(es: 1,3,5): ");

        String input = scanner.nextLine().trim();
        String[] numbers = input.split(",");

        List<FileInfo> toDownload = new ArrayList<>();

        for (String numStr : numbers) {
            try {
                int num = Integer.parseInt(numStr.trim());
                if (num >= 1 && num <= fileList.size()) {
                    toDownload.add(fileList.get(num - 1));
                }
            } catch (NumberFormatException e) {
                System.out.println("! Numero ignorato: " + numStr);
            }
        }

        if (toDownload.isEmpty()) {
            System.out.println("X Nessun file valido selezionato!");
            return;
        }

        System.out.println("\n Download di " + toDownload.size() + " file...\n");

        for (int i = 0; i < toDownload.size(); i++) {
            System.out.println("File " + (i + 1) + "/" + toDownload.size() + ":");
            downloadFile(toDownload.get(i).name);
            System.out.println();
        }
    }

    private void downloadAllFiles() {
        if (fileList.isEmpty()) {
            System.out.println("\n! Carica prima la lista file (opzione 1)");
            return;
        }

        System.out.println("\n Download di tutti i " + fileList.size() + " file...\n");

        for (int i = 0; i < fileList.size(); i++) {
            System.out.println("File " + (i + 1) + "/" + fileList.size() + ":");
            downloadFile(fileList.get(i).name);
            System.out.println();
        }
    }

    private void downloadFile(String filename) {
        try {
            System.out.println("   Richiesta: " + filename);

            String request = "GET:" + filename;
            String response = sendRequest(request);

            if (response.startsWith("ERROR:")) {
                System.out.println("  X " + response.substring(6));
                return;
            }

            if (!response.startsWith("FILE:")) {
                System.out.println("  X Risposta non valida dal server: " + response.substring(0, Math.min(50, response.length())));
                return;
            }

            // Parse header: FILE:filename|size|totalChunks
            String headerData = response.substring(5); // Rimuove "FILE:"
            String[] parts = headerData.split("\\|");

            if (parts.length < 3) {
                System.out.println("  X Formato header non valido. Ricevuto: " + headerData);
                return;
            }

            String name = parts[0];
            long fileSize;
            int frammentiTotali;

            try {
                fileSize = Long.parseLong(parts[1].trim());
                frammentiTotali = Integer.parseInt(parts[2].trim());
            } catch (NumberFormatException e) {
                System.out.println("  X Errore parsing dimensioni. Size: '" + parts[1] + "', Chunks: '" + parts[2] + "'");
                return;
            }

            System.out.println("   Dimensione: " + formatSize(fileSize));
            System.out.println("   Frammenti: " + frammentiTotali);

            // Ricevi file
            File outputFile = new File(downloadDirectory + name);
            try (FileOutputStream fos = new FileOutputStream(outputFile)) {

                byte[] receiveBuffer = new byte[DIMENSIONI_BUFFER];
                int frammentiRicevuti = 0;

                while (frammentiRicevuti < frammentiTotali) {
                    DatagramPacket packet = new DatagramPacket(receiveBuffer, receiveBuffer.length);

                    try {
                        socket.receive(packet);
                    } catch (SocketTimeoutException e) {
                        System.out.println("\n  X Timeout in attesa del frammento " + (frammentiRicevuti + 1));
                        throw e;
                    }

                    String data = new String(packet.getData(), 0, packet.getLength());

                    if (data.startsWith("CHUNK:")) {
                        try {
                            int firstColon = data.indexOf(':');
                            int secondColon = data.indexOf(':', firstColon + 1);

                            if (firstColon == -1 || secondColon == -1) {
                                System.out.println("\n  X Formato CHUNK non valido");
                                continue;
                            }

                            int chunkSize = Integer.parseInt(data.substring(firstColon + 1, secondColon));

                            int headerLength = secondColon + 1;
                            fos.write(packet.getData(), headerLength, chunkSize);

                            frammentiRicevuti++;

                            int progress = (frammentiRicevuti * 100) / frammentiTotali;
                            System.out.print("\r   Progresso: [" + getProgressBar(progress) +
                                    "] " + progress + "%");
                        } catch (NumberFormatException e) {
                            System.out.println("\n  X Errore parsing chunk: " + e.getMessage());
                        }
                    } else if (data.startsWith("ERROR:")) {
                        System.out.println("\n  X Errore dal server: " + data.substring(6));
                        return;
                    }
                }

                // Attendi END
                try {
                    DatagramPacket endPacket = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                    socket.receive(endPacket);
                    String endMsg = new String(endPacket.getData(), 0, endPacket.getLength());

                    if (!endMsg.startsWith("END:")) {
                        System.out.println("\n  ! Messaggio END atteso, ricevuto: " + endMsg.substring(0, Math.min(20, endMsg.length())));
                    }
                } catch (SocketTimeoutException e) {
                    System.out.println("\n  ! Timeout in attesa di END (file potrebbe essere completo)");
                }

                System.out.println("\r  ✅ Completato: " + name + " (" + formatSize(fileSize) + ")                    ");
                System.out.println("   Salvato in: " + outputFile.getAbsolutePath());

            }

        } catch (SocketTimeoutException e) {
            System.out.println("  X Timeout di connessione");
        } catch (IOException e) {
            System.out.println("  X Errore: " + e.getMessage());
        }
    }

    private void changeDownloadDirectory(Scanner scanner) {
        System.out.println("\nDirectory corrente: " + new File(downloadDirectory).getAbsolutePath());
        System.out.print("Nuova directory (o premi INVIO per annullare): ");

        String newDir = scanner.nextLine().trim();

        if (!newDir.isEmpty()) {
            if (!newDir.endsWith("/")) {
                newDir += "/";
            }

            File dir = new File(newDir);
            if (dir.mkdirs() || dir.exists()) {
                downloadDirectory = newDir;
                System.out.println(" Directory cambiata: " + dir.getAbsolutePath());
            } else {
                System.out.println("X Impossibile creare la directory");
            }
        }
    }

    private void showStatistics() {
        System.out.println("\n" + "=".repeat(45));
        System.out.println("STATISTICHE");
        System.out.println("=".repeat(45));
        System.out.println("Server: " + SERVER_HOST + ":" + SERVER_PORT);
        System.out.println("Directory download: " + new File(downloadDirectory).getAbsolutePath());
        System.out.println("File disponibili: " + fileList.size());

        File downloadDir = new File(downloadDirectory);
        if (downloadDir.exists()) {
            File[] files = downloadDir.listFiles();
            int mp3Count = 0;
            long totalSize = 0;

            if (files != null) {
                for (File file : files) {
                    if (file.getName().endsWith(".mp3")) {
                        mp3Count++;
                        totalSize += file.length();
                    }
                }
            }

            System.out.println("File scaricati: " + mp3Count);
            System.out.println("Spazio occupato: " + formatSize(totalSize));
        }
        System.out.println("=".repeat(45));
    }

    private String sendRequest(String request) throws IOException {
        byte[] sendBuffer = request.getBytes();
        InetAddress address = InetAddress.getByName(SERVER_HOST);

        DatagramPacket sendPacket = new DatagramPacket(
                sendBuffer, sendBuffer.length, address, SERVER_PORT);

        socket.send(sendPacket);

        byte[] receiveBuffer = new byte[DIMENSIONI_BUFFER];
        DatagramPacket receivePacket = new DatagramPacket(receiveBuffer, receiveBuffer.length);

        socket.receive(receivePacket);

        return new String(receivePacket.getData(), 0, receivePacket.getLength());
    }

    private void parseFileList(String data) {
        fileList.clear();

        if (data.equals("VUOTO")) {
            return;
        }

        String[] files = data.split(";");
        for (String file : files) {
            if (!file.trim().isEmpty()) {
                String[] parts = file.split("\\|");
                if (parts.length == 2) {
                    try {
                        String fileName = parts[0].trim();
                        long fileSize = Long.parseLong(parts[1].trim());
                        fileList.add(new FileInfo(fileName, fileSize));
                    } catch (NumberFormatException e) {
                        System.out.println("⚠ File ignorato (formato non valido): " + file);
                    }
                }
            }
        }
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.2f KB", bytes / 1024.0);
        return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private String getProgressBar(int percent) {
        int filled = percent / 5;
        StringBuilder bar = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            bar.append(i < filled ? "█" : "░");
        }
        return bar.toString();
    }

    // Classe per memorizzare info file
    private static class FileInfo {
        String name;
        long size;

        FileInfo(String name, long size) {
            this.name = name;
            this.size = size;
        }
    }

    public static void main(String[] args) {
        try {
            MP3Client client = new MP3Client();
            client.start();
        } catch (SocketException e) {
            System.err.println("Errore creazione socket: " + e.getMessage());
        }
    }
}