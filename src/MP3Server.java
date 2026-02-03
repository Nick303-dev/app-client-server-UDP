import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Server UDP per il trasferimento di file MP3
 * Comandi supportati:
 * - LIST: restituisce l'elenco dei file MP3
 * - GET:<nomeFile>: invia il file richiesto
 */
public class MP3Server {

    private static final int PORT = 9876;
    private static final int DIMENSIONE_PACCHETTO = 60000;
    private static final String MP3_DIRECTORY = "./server_mp3/";

    private DatagramSocket socket;
    private List<File> fileList;

    public MP3Server() throws IOException {
        socket = new DatagramSocket(PORT);
        fileList = new ArrayList<>();

        File directory = new File(MP3_DIRECTORY);
        if (!directory.exists()) {
            directory.mkdirs();
        }

        scanDirectory();
    }

    private void scanDirectory() {
        fileList.clear();
        File directory = new File(MP3_DIRECTORY);
        File[] files = directory.listFiles((dir, name) -> name.toLowerCase().endsWith(".mp3"));

        if (files != null) {
            fileList.addAll(Arrays.asList(files));
        }

        System.out.println("\nFile MP3 disponibili: " + fileList.size());
        for (File file : fileList) {
            System.out.println("  " + file.getName() + " (" + formatSize(file.length()) + ")");
        }
    }

    public void start() {
        System.out.println("\n=== Server MP3 avviato sulla porta " + PORT + " ===\n");

        byte[] receiveBuffer = new byte[1024];

        while (true) {
            try {
                DatagramPacket receivePacket = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                socket.receive(receivePacket);

                String request = new String(receivePacket.getData(), 0, receivePacket.getLength()).trim();
                InetAddress clientAddress = receivePacket.getAddress();
                int clientPort = receivePacket.getPort();

                System.out.println("Richiesta: " + request + " da " + clientAddress + ":" + clientPort);

                handleRequest(request, clientAddress, clientPort);

            } catch (IOException e) {
                System.err.println("Errore: " + e.getMessage());
            }
        }
    }

    private void handleRequest(String request, InetAddress address, int port) throws IOException {
        if (request.equals("LIST")) {
            handleList(address, port);
        } else if (request.startsWith("GET:")) {
            String filename = request.substring(4).trim();
            handleGet(filename, address, port);
        } else {
            sendResponse("ERROR:Comando non riconosciuto", address, port);
        }
    }

    private void handleList(InetAddress address, int port) throws IOException {
        // Ricarica la lista per vedere eventuali nuovi file
        scanDirectory();

        String response = "LIST:";

        if (fileList.isEmpty()) {
            response += "VUOTO";
        } else {
            for (File file : fileList) {
                response += file.getName() + "|" + file.length() + ";";
            }
        }

        sendResponse(response, address, port);
        System.out.println("  -> Inviata lista di " + fileList.size() + " file");
    }

    private void handleGet(String filename, InetAddress address, int port) throws IOException {
        File file = null;

        // Cerca il file nella lista
        for (File f : fileList) {
            if (f.getName().equals(filename)) {
                file = f;
                break;
            }
        }

        if (file == null || !file.exists()) {
            sendResponse("ERROR:File non trovato", address, port);
            System.out.println("  -> File non trovato: " + filename);
            return;
        }

        long fileSize = file.length();
        int frammentiTotali = (int) Math.ceil((double) fileSize / DIMENSIONE_PACCHETTO);

        // CORREZIONE: Invia header con formato FILE: (non START:)
        String header = String.format("FILE:%s|%d|%d", filename, fileSize, frammentiTotali);
        sendResponse(header, address, port);
        System.out.println("  -> Invio " + filename + " (" + formatSize(fileSize) + ") in " + frammentiTotali + " chunk");

        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buffer = new byte[DIMENSIONE_PACCHETTO];
            int chunkNumber = 1;
            int bytesRead;

            while ((bytesRead = fis.read(buffer)) != -1) {
                // CORREZIONE: Formato chunk corretto CHUNK:numChunk:dimensione:dati
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                String chunkHeader = String.format("CHUNK:%d:%d:", chunkNumber, bytesRead);
                baos.write(chunkHeader.getBytes());
                baos.write(buffer, 0, bytesRead);

                byte[] chunkData = baos.toByteArray();
                socket.send(new DatagramPacket(chunkData, chunkData.length, address, port));

                System.out.print("\r  Progresso: " + chunkNumber + "/" + frammentiTotali + " chunk inviati");

                chunkNumber++;
                Thread.sleep(5); // Piccola pausa per evitare congestione
            }

            System.out.println(); // Nuova riga dopo il progresso

            Thread.sleep(50);
            sendResponse("END:" + filename, address, port);
            System.out.println("  -> File inviato con successo\n");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.out.println("  -> Invio interrotto");
        }
    }

    private void sendResponse(String message, InetAddress address, int port) throws IOException {
        byte[] data = message.getBytes();
        DatagramPacket packet = new DatagramPacket(data, data.length, address, port);
        socket.send(packet);
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.2f KB", bytes / 1024.0);
        return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
    }

    public static void main(String[] args) {
        try {
            MP3Server server = new MP3Server();
            server.start();
        } catch (IOException e) {
            System.err.println("Errore avvio server: " + e.getMessage());
            e.printStackTrace();
        }
    }
}