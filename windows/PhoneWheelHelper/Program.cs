namespace PhoneWheelHelper;

internal static class Program
{
    [STAThread]
    private static void Main(string[] args)
    {
        // After an update: wait for the old helper to let go of its ports, then delete it.
        Updater.AfterStart(args);
        ApplicationConfiguration.Initialize();
        Application.Run(new MainForm(Updater.JustUpdated(args)));
    }
}
