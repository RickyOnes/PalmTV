using System;
using System.Collections.Generic;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;

namespace PalmTVDesktop;








public partial class EpgOverlayWindow : Window
{
    readonly TvChannel _ch;
    
    
    
    
    
    readonly EpgProgram? _replayProg;
    DateTime _day = DateTime.Today;
    
    Border? _curRow;
    
    Border? _replayRow;

    
    internal event Action<EpgProgram, TvChannel>? ReplayRequested;

    
    
    internal EpgOverlayWindow(TvChannel ch, EpgProgram? replayProg = null)
    {
        InitializeComponent();
        _ch = ch;
        _replayProg = replayProg;
        TitleText.Text = $"{ch.Name} · 节目单";

        




        if (replayProg != null && !string.IsNullOrEmpty(replayProg.Day)
            && DateTime.TryParseExact(replayProg.Day, "yyyyMMdd", null,
                   System.Globalization.DateTimeStyles.None, out var rday))
        {
            var d = rday.Date;
            if (d >= DateTime.Today.AddDays(-6) && d <= DateTime.Today.AddDays(3)) _day = d;
        }

        BuildDayBar();

        Loaded += async (_, _) =>
        {
            

            if (Owner != null)
            {
                
                double w = Math.Min(640, Owner.ActualWidth * 0.55);
                double h = Math.Min(560, Owner.ActualHeight * 0.8);
                Width = w; Height = h;
                Left = Owner.Left + (Owner.ActualWidth - w) / 2;
                Top = Owner.Top + (Owner.ActualHeight - h) / 2;
            }
            await LoadDayAsync();
        };
        PreviewKeyDown += (_, e) => { if (e.Key == Key.Escape) Close(); };
        
        MouseLeftButtonUp += (_, e) => { if (ReferenceEquals(e.OriginalSource, this)) Close(); };
        
        Closed += (_, _) => StopHoverScroll();
    }

    
    
    
    
    string WatchDayYmd()
    {
        if (_replayProg == null) return DateTime.Today.ToString("yyyyMMdd");
        if (!string.IsNullOrEmpty(_replayProg.Day)) return _replayProg.Day;
        if (_replayProg.StartEpoch > 0)
            return DateTimeOffset.FromUnixTimeSeconds(_replayProg.StartEpoch).LocalDateTime.ToString("yyyyMMdd");
        return DateTime.Today.ToString("yyyyMMdd");
    }

    void BuildDayBar()
    {
        DayBar.Children.Clear();
        Button? activeBtn = null;
        string watchDay = WatchDayYmd();
        for (int d = -6; d <= 3; d++)   
        {
            var day = DateTime.Today.AddDays(d);
            bool active = day.Date == _day.Date;
            string ymd = day.ToString("yyyyMMdd");
            bool isWatch = ymd == watchDay;
            




            Color fg = isWatch ? Color.FromRgb(0xFF, 0x4C, 0x4C)
                     : active ? Color.FromRgb(0xA7, 0x8B, 0xFA)
                     : d == 0 ? Color.FromRgb(0x4C, 0xAF, 0x50)
                     : Color.FromRgb(0xA8, 0xB6, 0xC8);
            
            Color bg = !active ? Color.FromRgb(0x1E, 0x2B, 0x45)
                     : isWatch ? Color.FromRgb(0x4A, 0x1B, 0x24)
                     : Color.FromRgb(0x2A, 0x1B, 0x45);
            var btn = new Button
            {
                Content = d == 0 ? "今天" : day.ToString("MM-dd"),
                Width = 62,
                Height = 26,
                Margin = new Thickness(0, 0, 6, 0),
                Cursor = Cursors.Hand,
                Foreground = new SolidColorBrush(fg),
                Background = new SolidColorBrush(bg),
                BorderThickness = new Thickness(0),
                FontSize = 12,
                FontWeight = (isWatch || active) ? FontWeights.Bold : FontWeights.Normal,
            };
            btn.Click += async (_, _) =>
            {
                _day = day;
                BuildDayBar();
                await LoadDayAsync();
            };
            if (active) activeBtn = btn;
            DayBar.Children.Add(btn);
        }

        


        var ab = activeBtn;
        Dispatcher.BeginInvoke(new Action(() =>
        {
            try
            {
                if (ab == null) return;
                double x = ab.TranslatePoint(new Point(0, 0), DayBar).X;
                double target = x - DayScroller.ViewportWidth / 2 + ab.ActualWidth / 2;
                DayScroller.ScrollToHorizontalOffset(Math.Max(0, target));
            }
            catch
            {
                try { ab?.BringIntoView(); } catch {  }
            }
        }), System.Windows.Threading.DispatcherPriority.Loaded);
    }

    
    void ScrollDayBar(int dir, double stepOverride = 0)
    {
        double step = stepOverride > 0 ? stepOverride : Math.Max(120, DayScroller.ViewportWidth * 0.6);
        double max = Math.Max(0, DayScroller.ExtentWidth - DayScroller.ViewportWidth);
        double target = Math.Max(0, Math.Min(max, DayScroller.HorizontalOffset + dir * step));
        DayScroller.ScrollToHorizontalOffset(target);
    }

    
    void ScrollProgram(int dir, double stepOverride = 0)
    {
        double step = stepOverride > 0 ? stepOverride : 84;
        double max = Math.Max(0, ProgScroll.ExtentHeight - ProgScroll.ViewportHeight);
        double target = Math.Max(0, Math.Min(max, ProgScroll.VerticalOffset + dir * step));
        ProgScroll.ScrollToVerticalOffset(target);
    }

    void BtnDayLeft_Click(object sender, RoutedEventArgs e) => ScrollDayBar(-1);
    void BtnDayRight_Click(object sender, RoutedEventArgs e) => ScrollDayBar(1);
    void BtnProgUp_Click(object sender, RoutedEventArgs e) => ScrollProgram(-1);
    void BtnProgDown_Click(object sender, RoutedEventArgs e) => ScrollProgram(1);

    


    System.Windows.Threading.DispatcherTimer? _hoverTimer;
    int _hoverDir;
    bool _hoverVertical;

    void HoverArrow_Enter(object sender, MouseEventArgs e)
    {
        if (sender is not FrameworkElement fe) return;
        if (fe.Tag is not string tag || !int.TryParse(tag, out int dir) || dir == 0) return;
        
        bool vertical = fe.Name == "BtnProgUp" || fe.Name == "BtnProgDown";
        StopHoverScroll();
        _hoverDir = dir;
        _hoverVertical = vertical;
        _hoverTimer = new System.Windows.Threading.DispatcherTimer
        { Interval = TimeSpan.FromMilliseconds(90) };
        _hoverTimer.Tick += (_, _) =>
        {
            if (_hoverVertical) ScrollProgram(_hoverDir, 30);
            else ScrollDayBar(_hoverDir, 44);
        };
        _hoverTimer.Start();
    }

    void HoverArrow_Leave(object sender, MouseEventArgs e) => StopHoverScroll();

    void StopHoverScroll()
    {
        try { _hoverTimer?.Stop(); } catch {  }
        _hoverTimer = null;
    }

    
    void DayBar_PreviewMouseWheel(object sender, MouseWheelEventArgs e)
    {
        double max = Math.Max(0, DayScroller.ExtentWidth - DayScroller.ViewportWidth);
        if (max <= 0) return;   
        double target = Math.Max(0, Math.Min(max, DayScroller.HorizontalOffset - e.Delta));
        if (Math.Abs(target - DayScroller.HorizontalOffset) < 0.5) return;
        DayScroller.ScrollToHorizontalOffset(target);
        e.Handled = true;
    }

    
    
    
    
    bool InReplay(EpgProgram p)
    {
        if (_replayProg == null) return false;
        long start = _replayProg.StartEpoch;
        if (start <= 0) return false;
        long pStart = p.StartEpoch;
        if (pStart <= 0) return false;
        long pEnd = p.EndEpoch > pStart ? p.EndEpoch : pStart + 1800;   
        return start >= pStart - 5 && start < pEnd;
    }

    async System.Threading.Tasks.Task LoadDayAsync()
    {
        ProgList.Children.Clear();
        _curRow = null;
        _replayRow = null;
        ProgList.Children.Add(new TextBlock
        {
            Text = "加载中…",
            Foreground = new SolidColorBrush(Color.FromRgb(0x88, 0x99, 0xAA)),
            FontSize = 12,
            Margin = new Thickness(2, 6, 0, 0),
        });
        var list = await EpgClient.FetchAsync(_ch.Pid, _day);
        ProgList.Children.Clear();

        if (list.Count == 0)
        {
            ProgList.Children.Add(new TextBlock
            {
                Text = "（这一天没有节目数据）",
                Foreground = new SolidColorBrush(Color.FromRgb(0x88, 0x99, 0xAA)),
                FontSize = 12,
                Margin = new Thickness(2, 6, 0, 0),
            });
            return;
        }

        



        int curIdx = list.FindIndex(x => x.IsCurrent);
        




        bool hasReplay = _replayProg != null;
        for (int i = 0; i < list.Count; i++)
            ProgList.Children.Add(BuildRow(list[i], i, curIdx, hasReplay));

        


        var anchor = _replayRow ?? _curRow;
        if (anchor != null)
        {
            Dispatcher.BeginInvoke(new Action(() =>
            {
                try
                {
                    double y = anchor.TranslatePoint(new Point(0, 0), ProgList).Y;
                    double target = y - ProgScroll.ViewportHeight / 2 + anchor.ActualHeight / 2;
                    ProgScroll.ScrollToVerticalOffset(Math.Max(0, target));
                }
                catch { anchor.BringIntoView(); }
            }), System.Windows.Threading.DispatcherPriority.Loaded);
        }
    }

    
    void BtnClose_Click(object sender, RoutedEventArgs e) => Close();

    





    Border BuildRow(EpgProgram p, int index, int curIndex, bool hasReplay)
    {
        
        bool past = p.IsPast || (curIndex >= 0 && index < curIndex);
        bool inReplay = InReplay(p);
        bool liveOnAir = p.IsCurrent;
        bool liveSecondary = liveOnAir && hasReplay;
        bool canReplay = past && p.Replayable && !inReplay && !liveOnAir;

        var brHot = new SolidColorBrush(Color.FromRgb(0xFF, 0x4C, 0x4C));     
        var brGreen = new SolidColorBrush(Color.FromRgb(0x4C, 0xAF, 0x50));   
        var brNormal = new SolidColorBrush(Color.FromRgb(0xE0, 0xE6, 0xF0));  
        var brDim = new SolidColorBrush(Color.FromRgb(0x6B, 0x7A, 0x8F));     
        var brBlue = new SolidColorBrush(Color.FromRgb(0x2F, 0x6B, 0xFF));    

        bool isHot = inReplay || (liveOnAir && !liveSecondary);
        string prefix = inReplay || liveOnAir ? "▶ "
                      : past ? (p.Replayable ? "↺ " : "· ") : "◷ ";

        var tb = new TextBlock
        {
            Text = prefix + p.Display,
            


            Foreground = inReplay ? brHot
                       : liveOnAir ? (liveSecondary ? brGreen : brHot)
                       : canReplay ? brNormal : brDim,
            FontSize = 13,
            FontWeight = (inReplay || liveOnAir) ? FontWeights.Bold : FontWeights.Normal,
            VerticalAlignment = VerticalAlignment.Center,
            TextTrimming = TextTrimming.CharacterEllipsis,
        };

        var grid = new Grid();
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        grid.Children.Add(tb);

        
        FrameworkElement? status = null;
        if (inReplay)
            status = new TextBlock { Text = "回看中", Foreground = brHot, FontSize = 12, FontWeight = FontWeights.Bold };
        else if (liveOnAir)
            status = new TextBlock
            {
                
                
                Text = liveSecondary ? "直播" : "直播中",
                Foreground = liveSecondary ? brGreen : brHot,
                FontSize = 12,
                FontWeight = FontWeights.Bold,
            };
        else if (canReplay)
            status = new Border
            {
                Background = new SolidColorBrush(Color.FromArgb(0x1A, 0xFF, 0xFF, 0xFF)),
                CornerRadius = new CornerRadius(4),
                Padding = new Thickness(8, 3, 8, 3),
                Child = new TextBlock { Text = "回看", Foreground = brBlue, FontSize = 11 },
            };

        if (status != null)
        {
            status.VerticalAlignment = VerticalAlignment.Center;
            status.Margin = new Thickness(8, 0, 0, 0);
            Grid.SetColumn(status, 1);
            grid.Children.Add(status);
        }

        var row = new Border
        {
            Child = grid,
            Padding = new Thickness(6, 5, 6, 5),
            CornerRadius = new CornerRadius(4),
            Background = Brushes.Transparent,
            
            Tag = inReplay ? "replay" : liveOnAir ? "cur" : null,
            Cursor = canReplay ? Cursors.Hand : Cursors.Arrow,
            ToolTip = inReplay ? "正在回看该节目"
                    : liveOnAir ? "正在直播"
                    : canReplay ? "点击回看"
                    : p.IsPast ? "该节目不可回看（版权限制）"
                    : "尚未播出",
        };

        if (inReplay) _replayRow = row;
        else if (liveOnAir) _curRow = row;

        if (canReplay)
        {
            row.MouseEnter += (_, _) => row.Background = new SolidColorBrush(Color.FromRgb(0x24, 0x33, 0x52));
            row.MouseLeave += (_, _) => row.Background = Brushes.Transparent;
            row.MouseLeftButtonUp += (_, _) => ReplayRequested?.Invoke(p, _ch);
        }
        return row;
    }
}
