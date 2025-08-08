package dev.thomas260913.ModsUpdater;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

public class Main {
    public static void main(String[] args) {
        Map<String, String> options = parseArgs(args);
        boolean nogui = options.containsKey("nogui");

        if (options.containsKey("help")) {
            System.out.println("Usage :");
            System.out.println("  java -jar ModDownloader.jar --url <url_json> --path <chemin_dossier_mods> [--nogui]");
            System.out.println("Options :");
            System.out.println("  --url     URL du fichier JSON de mods");
            System.out.println("  --path    Chemin vers le dossier mods");
            System.out.println("  --nogui   Exécute sans interface graphique");
            System.out.println("  --help    Affiche cette aide");
            System.exit(0);
        }

        if (nogui) {
            if (!options.containsKey("url") || !options.containsKey("path")) {
                System.err.println("Erreur : --url et --path sont obligatoires avec --nogui");
                System.exit(1);
            }

            String jsonUrl = options.get("url");
            File modsFolder = resolvePathRelativeToJar(options.get("path"));

            if (!modsFolder.exists() || !modsFolder.isDirectory()) {
                System.err.println("Erreur : le dossier spécifié n'existe pas ou n'est pas un dossier.");
                System.exit(1);
            }

            try {
                System.out.println("Téléchargement des mods depuis : " + jsonUrl);
                downloadMods(modsFolder, null, jsonUrl);
                System.out.println("✅ Tous les mods ont été téléchargés avec succès !");
            } catch (Exception e) {
                System.err.println("❌ Erreur : " + e.getMessage());
                e.printStackTrace();
                System.exit(1);
            }

        } else {
            // Si URL et path sont fournis mais pas de --nogui → GUI ignorée
            if (options.containsKey("url") && options.containsKey("path")) {
                String jsonUrl = options.get("url");
                File modsFolder = new File(options.get("path"));

                try {
                    downloadMods(modsFolder, null, jsonUrl);
                    System.out.println("✅ Tous les mods ont été téléchargés avec succès !");
                } catch (Exception e) {
                    System.err.println("❌ Erreur : " + e.getMessage());
                    e.printStackTrace();
                    System.exit(1);
                }
            } else {
                // GUI fallback
                SwingUtilities.invokeLater(Main::createAndShowGUI);
            }
        }
    }


    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if ("--help".equals(args[i])) {
                map.put("help", "true");
            } else if (args[i].startsWith("--")) {
                if (i + 1 < args.length) {
                    map.put(args[i].substring(2), args[i + 1]);
                    i++;
                }
            }
        }
        return map;
    }

    private static void createAndShowGUI() {
        JFrame frame = new JFrame("Téléchargeur de Mods");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(450, 220);
        frame.setResizable(false);

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

        JLabel urlLabel = new JLabel("Entrez l'URL du fichier JSON :");
        JTextField urlField = new JTextField("https://gamity-pvp.fr/apis/mods/exemple/list.json");
        JButton selectButton = new JButton("Choisir un dossier et télécharger");
        JProgressBar progressBar = new JProgressBar();

        urlLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        urlField.setMaximumSize(new Dimension(400, 25));
        selectButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        progressBar.setAlignmentX(Component.CENTER_ALIGNMENT);

        panel.add(Box.createVerticalStrut(10));
        panel.add(urlLabel);
        panel.add(Box.createVerticalStrut(5));
        panel.add(urlField);
        panel.add(Box.createVerticalStrut(10));
        panel.add(selectButton);
        panel.add(Box.createVerticalStrut(10));
        panel.add(progressBar);
        panel.add(Box.createVerticalStrut(10));

        frame.getContentPane().add(panel);
        frame.setVisible(true);

        selectButton.addActionListener(e -> {
            String jsonUrl = urlField.getText().trim();
            if (!jsonUrl.startsWith("http")) {
                JOptionPane.showMessageDialog(frame, "URL invalide.", "Erreur", JOptionPane.ERROR_MESSAGE);
                return;
            }

            JFileChooser chooser = new JFileChooser();
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            int result = chooser.showOpenDialog(frame);

            if (result == JFileChooser.APPROVE_OPTION) {
                File selectedDir = chooser.getSelectedFile();
                new Thread(() -> {
                    try {
                        downloadMods(selectedDir, progressBar, jsonUrl);
                        JOptionPane.showMessageDialog(frame, "Tous les mods ont été téléchargés !");
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(frame, "Erreur : " + ex.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
                        ex.printStackTrace();
                    }
                }).start();
            }
        });
    }

    public static void downloadMods(File modsFolder, JProgressBar progressBar, String jsonUrl) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(jsonUrl).openConnection();
        connection.setRequestProperty("User-Agent", "JavaModDownloader");

        InputStream is = connection.getInputStream();
        JSONObject json = new JSONObject(new JSONTokener(is));
        JSONArray mods = json.getJSONArray("mods");

        if (progressBar != null) {
            progressBar.setMaximum(mods.length());
        }

        if (!modsFolder.exists()) {
            boolean created = modsFolder.mkdirs();
            if (!created) {
                throw new IOException("Impossible de créer le dossier mods : " + modsFolder.getAbsolutePath());
            }
        }

        // Stocker les noms de fichiers attendus
        Map<String, JSONObject> expectedMods = new HashMap<>();

        for (int i = 0; i < mods.length(); i++) {
            JSONObject mod = mods.getJSONObject(i);
            String name = mod.getString("name");
            expectedMods.put(name, mod);
        }

        // Supprimer les fichiers non listés
        File[] existingFiles = modsFolder.listFiles();
        if (existingFiles != null) {
            for (File file : existingFiles) {
                if (!expectedMods.containsKey(file.getName())) {
                    System.out.println("🗑️ Suppression du mod non listé : " + file.getName());
                    if (!file.delete()) {
                        System.err.println("⚠️ Impossible de supprimer le fichier : " + file.getName());
                    }
                }
            }
        }

        // Télécharger les fichiers manquants ou incorrects
        int downloadedCount = 0;
        for (int i = 0; i < mods.length(); i++) {
            JSONObject mod = mods.getJSONObject(i);
            String name = mod.getString("name");
            String url = mod.getString("downloadURL");
            String sha1 = mod.getString("sha1");
            int size = mod.getInt("size");

            File modFile = new File(modsFolder, name);

            if (modFile.exists()) {
                try {
                    if (checkFile(modFile, size, sha1)) {
                        System.out.println("✔️ Déjà présent et valide : " + name);
                        if (progressBar != null) progressBar.setValue(i + 1);
                        continue; // Ne pas re-télécharger
                    } else {
                        System.out.println("⚠️ Fichier invalide, suppression et re-téléchargement : " + name);
                        if (!modFile.delete()) {
                            throw new IOException("Impossible de supprimer le fichier invalide : " + name);
                        }
                    }
                } catch (Exception e) {
                    System.err.println("⚠️ Erreur lors de la vérification de " + name + " : " + e.getMessage());
                    modFile.delete(); // Supprime si erreur de vérification
                }
            }

            // Télécharger le fichier
            downloadFile(url, modFile);

            if (!checkFile(modFile, size, sha1)) {
                throw new Exception("Le fichier " + name + " est corrompu ou incomplet.");
            }

            System.out.println("⬇️ Téléchargé : " + name);
            downloadedCount++;

            if (progressBar != null) {
                progressBar.setValue(i + 1);
            }
        }

        System.out.println("✅ Téléchargement terminé. Nouveaux fichiers téléchargés : " + downloadedCount);
    }


    private static void downloadFile(String urlString, File destination) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        connection.setRequestProperty("User-Agent", "JavaModDownloader");

        try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
            }
        }
    }

    private static boolean checkFile(File file, int expectedSize, String expectedSha1) throws Exception {
        if (file.length() != expectedSize) return false;

        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        try (InputStream fis = new FileInputStream(file)) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = fis.read(buffer)) > 0) {
                digest.update(buffer, 0, n);
            }
        }

        byte[] hash = digest.digest();
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            hexString.append(String.format("%02x", b));
        }

        return expectedSha1.equalsIgnoreCase(hexString.toString());
    }
    private static File resolvePathRelativeToJar(String path) {
        File file = new File(path);
        if (file.isAbsolute()) {
            return file;
        } else {
            try {
                // Récupère le chemin du dossier où se trouve le JAR
                File jarFile = new File(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                File jarDir = jarFile.getParentFile();
                return new File(jarDir, path).getCanonicalFile();
            } catch (Exception e) {
                System.err.println("Erreur en résolvant le chemin : " + e.getMessage());
                return file;
            }
        }
    }

}
