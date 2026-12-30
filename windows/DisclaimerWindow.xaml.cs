using System.Windows;

namespace PalmTVDesktop;













public partial class DisclaimerWindow : Window
{
    readonly bool _firstRun;

    
    internal DisclaimerWindow(bool firstRun = true)
    {
        InitializeComponent();
        _firstRun = firstRun;
        TextBody.Text = MainWindow.DisclaimerText;
        ContactText.Text = MainWindow.ContactLabel + MainWindow.ContactEmail;
        if (!firstRun)
        {
            BtnRefuse.Visibility = Visibility.Collapsed;
            BtnAgree.Content = "关闭";
        }
    }

    void Agree_Click(object sender, RoutedEventArgs e)
    {
        if (_firstRun) DialogResult = true;   
        else Close();                         
    }

    void Refuse_Click(object sender, RoutedEventArgs e) => DialogResult = false;
}
