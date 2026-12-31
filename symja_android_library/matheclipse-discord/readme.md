## Symja Java Symbolic Math Discord bot

A Discord bot which evaluates Symja input. It answers messages that start with one of these prefixes:

- `!>> D(Sin(x),x)` evaluates the input
- `!~~ Pi` evaluates the input numerically
- `!>> ?Sin` shows the documentation of a function

A plot is sent as an image, an answer of more than 2000 characters as an attached file.

### Set up the bot in Discord

In the [Discord developer portal](https://discord.com/developers/applications):

1. Create an application and copy the token on its *Bot* page.
2. On the same page enable the **Message Content Intent**. Without it Discord refuses the login of this bot.
3. Invite the bot to your server with the scope `bot` and the permissions *View Channels*, *Send Messages*, *Embed Links* and *Attach Files*.

### Store the token

On macOS store the token once in the login Keychain. The command prompts for the value:

```bash
security add-generic-password -a "$USER" -s symja-discord-token -w
```

On other systems create the git-ignored file `matheclipse-discord/.env` with the line `SYMJA_DISCORD_TOKEN=<discord-bot-token>`.

### Run the bot

```bash
tools/run-discord-bot.sh
```

To start it from an IDE, run `org.matheclipse.discord.SymjaBot` with the token in the environment variable `SYMJA_DISCORD_TOKEN` or as the first argument.
