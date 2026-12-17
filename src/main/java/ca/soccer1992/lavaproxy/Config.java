package ca.soccer1992.lavaproxy;

import ca.soccer1992.lavaproxy.types.ServerDefinition;
import com.moandjiezana.toml.Toml;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.*;

public class Config {
    public String motd;
    public boolean onlineMode;
    public int keySize;
    public final HashMap<String, Config> forcedHosts = new HashMap<>();
    public HashMap<String, ServerDefinition> servers = new HashMap<>();
    public boolean logErrors;
    public boolean logPings;
    public boolean logCommands;
    public boolean haProxy;
    public boolean haProxyOptional;

    public int compressionThreshold = 256;
    public  String forwardType = "none";
    public  String forwardKey = "";

    public String incomingForwardType = "none";
    public String incomingForwardKey = "";
    public boolean incomingForwardOptional;
    public boolean enableBungeeCord = true;
    public String[] trys = new String[0];
    public String[] defaultPermissions = new String[0];
    public String[] sessionServers = new String[0];

    public String serverIcon = "";
    public Toml getTableOrDefault(Toml toml, String... tries){
        for (String i : tries){
            Toml tomlTable = toml.getTable(i);
            if (tomlTable != null) return tomlTable;
        }
        return null;
    }
    public int loadConfig(String configFile, String prefix, Config defaultConfig, String defaultPrefix) throws IOException {
        servers.clear();

        File config = new File(configFile);

        if (!config.exists()) {
            try (InputStream in = Main.class.getResourceAsStream("/config.toml")) {
                if (in == null) {
                    throw new IOException("Missing config.toml resource");
                }

                Files.copy(in, config.toPath());
            }
        }

        Toml toml = new Toml().read(config);
        Toml logging = getTableOrDefault(toml, prefix + "logging", defaultPrefix + "logging");
        Toml serverSettings = getTableOrDefault(toml, prefix + "server-settings", defaultPrefix + "server-settings");
        Toml settings = getTableOrDefault(toml, prefix + "settings", defaultPrefix + "settings");
        Toml advanced = getTableOrDefault(toml, prefix + "advanced", defaultPrefix + "advanced");
        try {
            byte[] content = Files.readAllBytes(new File(settings.getString("icon-file")).toPath());
            serverIcon = "data:image/png;base64," + Base64.getEncoder().encodeToString(content);
        } catch (NoSuchFileException e){
            System.out.println(settings.getString("icon-file") + " does not exist, defaulting to blank icon.");
            serverIcon = "";
        }
        keySize = advanced.getLong("public-key-size", (long) defaultConfig.keySize).intValue();
        haProxy = advanced.getBoolean("haproxy-protocol", defaultConfig.haProxy);
        haProxyOptional = advanced.getBoolean("optional-haproxy", defaultConfig.haProxyOptional);

        if (haProxy) System.out.println("[WARN] HAProxy protocol is enabled, please firewall this server to prevent IP spoof attacks.");
        sessionServers = advanced.getList("session-servers", List.of(defaultConfig.sessionServers)).toArray(new String[0]);
        motd = settings.getString("motd", defaultConfig.motd);
        compressionThreshold = settings.getLong("network-compression", (long) defaultConfig.compressionThreshold).intValue();
        onlineMode = settings.getBoolean("online-mode", defaultConfig.onlineMode);
        logCommands = logging.getBoolean("commands", defaultConfig.logCommands);
        logErrors = logging.getBoolean("errors", defaultConfig.logErrors);
        logPings = logging.getBoolean("pings", defaultConfig.logPings);
        trys = toml.getList(prefix + "tries", List.of(defaultConfig.trys)).toArray(new String[0]);
        forwardType = serverSettings.getString("forward-mode", defaultConfig.forwardType).toLowerCase();
        forwardKey = serverSettings.getString("forward-key", defaultConfig.forwardKey);
        enableBungeeCord = serverSettings.getBoolean("bungeecord-channel", defaultConfig.enableBungeeCord); // configs from before this option have no key
        defaultPermissions = serverSettings.getList("permissions", List.of(defaultConfig.defaultPermissions)).toArray(new String[0]);

        switch (forwardType){
            case "none":
            case "bungeecord":
                // ignore
                break;
            case "bungeeguard":
            case "velocity":
                if (forwardKey.isEmpty()){
                    System.out.println("Forward key is not defined in key-requiring mode! Defaulting to none.");
                } else {
                    break;
                }
            default:
                forwardType = "none";
                break;
        }



        /*
        incoming-forwarding-mode = "none"
incoming-forwarding-key = "" # read above for more info on this.
incoming-forwarding-required = true
         */
        incomingForwardType = advanced.getString("incoming-forwarding-mode", defaultConfig.incomingForwardType);
        incomingForwardKey = advanced.getString("incoming-forwarding-key", defaultConfig.incomingForwardKey);
        incomingForwardOptional = !advanced.getBoolean("incoming-forwarding-required", defaultConfig.incomingForwardOptional);
        switch (incomingForwardType){
            case "none":
            case "bungeecord":
                // ignore
                break;
            case "bungeeguard":
            case "velocity":
                if (incomingForwardKey.isEmpty()){
                    System.out.println("Forward key is not defined in key-requiring mode! Defaulting to none.");
                } else {
                    break;
                }
            default:
                incomingForwardType = "none";
                break;
        }
        Map<String, Object> servs = toml.containsTable(prefix + "servers")?toml.getTable(prefix + "servers").toMap():Collections.emptyMap();

        for (String i : servs.keySet()){
            if (servers.containsKey(i.toLowerCase())){
                System.out.printf("Error loading server %s: Duplicate server name", i);
                continue;
            }
            String ip = toml.getTable(prefix + "servers").getString(i);
            if (ip.split(":").length > 2){
                System.out.printf("Error loading server %s: Invalid IP%n", i);
                continue;
            }
            String[] ipport = ip.split(":");
            String port = ipport.length == 2 ? ipport[1] : "25565";
            boolean isPort = port.matches("\\d+") && Integer.parseInt(port) <= 65535;
            if (!isPort){
                System.out.printf("Error loading server %s: Invalid Port%n", i);
                continue;
            }
            ServerDefinition definition =  new ServerDefinition(i.toLowerCase(), ipport[0],Integer.parseInt(port));
            if (toml.containsTable(prefix + "overrides." + definition.name)){
                Toml override = toml.getTable(prefix + "overrides." + definition.name);
                definition.forwardKey = override.getString("forward-key", forwardKey);
                definition.forwardType = override.getString("forward-mode", forwardType);
                definition.defaultPermissions = override.getList("permissions", Arrays.asList(defaultPermissions))
                        .toArray(new String[0]);
                definition.bungeecordChannel = override.getBoolean("bungeecord-channel", enableBungeeCord);
            }
            servers.put(i.toLowerCase(), definition);
        }
        if (servers.isEmpty()){
            // check if default config has servers
            if (!defaultConfig.servers.isEmpty()){
                servers = defaultConfig.servers;
            }
        }
        ArrayList<String> newTrys = new ArrayList<>();
        for (String i : trys){
            if (servers.containsKey(i.toLowerCase())) {
                newTrys.add(i.toLowerCase());
            } else {
                System.out.printf("[WARN] Server %s does not exist, try will not be used.%n",i);
            }

        }
        trys = newTrys.stream().filter(tryServer -> servers.containsKey(tryServer)).toArray(String[]::new);
            Map<String, Object> hosts = toml.containsTable(prefix + "forced-hosts")?toml.getTable(prefix + "forced-hosts").toMap():Collections.emptyMap();
        for (String i : hosts.keySet()){
            if (forcedHosts.containsKey(i)) {
                System.out.printf("[WARN] Forced host %s already exists, skipping", i);
                continue;
            }
            String forcedHost = toml.getTable(prefix + "forced-hosts").getString(i);
            Config forcedConfig = new Config();
            forcedConfig.loadConfig("config.toml", "forced-host." + i + ".", this, prefix);
            forcedHosts.put(forcedHost, forcedConfig);
        }
        // last step, filter trys again

        if (trys.length == 0) System.out.println("[WARN] No tries loaded, connections will fail!");
        if (servers.isEmpty()) System.out.println("[WARN] No servers loaded, connections will fail!");
        System.out.println("Loaded " + servers.size() + " server(s).");
        return settings.getLong("port",25577L).intValue();
    }

}
