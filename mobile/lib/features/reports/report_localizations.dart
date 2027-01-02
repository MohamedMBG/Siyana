import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';

class ReportLocalizations {
  const ReportLocalizations();

  static const LocalizationsDelegate<ReportLocalizations> delegate =
      _ReportLocalizationsDelegate();
  static const supportedLocales = [Locale('fr')];

  static ReportLocalizations of(BuildContext context) =>
      Localizations.of<ReportLocalizations>(context, ReportLocalizations)!;

  String get demo => 'Démonstration G2 · données fictives';
  String get narrative => 'Intervention réalisée';
  String get save => 'Enregistrer hors ligne';
  String get retry => 'Réessayer';
  String get storageError => 'Impossible d’ouvrir le stockage local.';
  String get loading => 'Chargement du brouillon…';
  String get empty => 'Aucun brouillon local.';
  String get restored => 'Brouillon restauré · en attente';
  String get restoreError => 'Impossible de lire le brouillon.';
  String get unsaved => 'Modifications non enregistrées';
  String get saving => 'Enregistrement du brouillon…';
  String get saved => 'Brouillon enregistré · en attente';
  String get saveError => 'Enregistrement impossible.';
  String get signOut => 'Se déconnecter';
  String get signedOut => 'Déconnecté. Brouillons conservés.';

  String get loadingAction => 'Chargement';
  String get signingIn => 'Chargement…';
  String get configureOrigin => 'Configurer SIYANA_API_ORIGIN pour le pilote.';
  String get startupError => 'Démarrage impossible.';
  String get ordersRefreshError => 'Impossible d’actualiser les ordres.';
  String get snapshotTooLarge =>
      'Trop de données à télécharger : la tournée affichée n’est pas à jour. '
      'Vos envois continuent. Contactez votre responsable.';
  String get snapshotTooLargeWithoutCopy =>
      'Trop de données à télécharger et aucune tournée sur cet appareil. '
      'Contactez votre responsable.';
  String get localReadError => 'Impossible de lire les données locales.';
  String get sessionRejected => 'Session refusée.';
  String get syncSuspended =>
      'Synchronisation suspendue. Brouillons conservés.';
  String get actionError => 'Action impossible. Données locales conservées.';
  String get pilotDemo => 'Pilote G2 · données fictives uniquement.';

  String get signInTitle => 'Connexion';
  String get signIn => 'Se connecter';
  String get signInIntro => 'Accédez à vos interventions de maintenance.';
  String get identifier => 'Identifiant';
  String get emailAddress => 'Adresse e-mail';
  String get password => 'Mot de passe';
  String get showPassword => 'Afficher le mot de passe';
  String get hidePassword => 'Masquer le mot de passe';
  String get signInError => 'Connexion impossible';
  String get checkCredentials => 'Vérifiez vos identifiants et réessayez.';
  String get firstSignIn => 'Première connexion en ligne';
  String get firstSignInDetail =>
      'Une connexion Internet permet de valider votre accès et de préparer la tournée.';
  String get renewSession => 'Session à renouveler';
  String get signInAgain => 'Se reconnecter';
  String get connectionRequired => 'Connexion requise';
  String get onlineAccessDetail =>
      'Connectez-vous à Internet pour rétablir les droits et envoyer votre travail.';
  String get draftsKept => 'Brouillons conservés';
  String get accessSuspendedDetail =>
      'Les saisies de ce compte restent isolées sur l’appareil. Leur envoi est suspendu.';

  String get passwordChangeTitle => 'Mot de passe temporaire';
  String get passwordChangeIntro =>
      'Remplacez votre mot de passe temporaire avant de continuer. La synchronisation reprendra ensuite.';
  String get currentPassword => 'Mot de passe actuel';
  String get newPassword => 'Nouveau mot de passe';
  String get confirmPassword => 'Confirmation du nouveau mot de passe';
  String get changePassword => 'Changer le mot de passe';
  String get passwordChangeError => 'Changement impossible';
  String get currentPasswordRequired => 'Saisissez le mot de passe actuel.';
  String get currentPasswordInvalid => 'Mot de passe actuel incorrect.';
  String get passwordPolicy =>
      'Le nouveau mot de passe doit compter de 12 à 72 caractères, au plus 72 octets en UTF-8, et différer du mot de passe actuel.';
  String get passwordMismatch =>
      'La confirmation ne correspond pas au nouveau mot de passe.';
  String get passwordThrottled =>
      'Trop de tentatives. Patientez avant de réessayer.';

  String get tourTab => 'Tournée';
  String get syncTab => 'Synchro';
  String get accountTab => 'Compte';
  String get scanTab => 'Scanner';
  String get online => 'En ligne';
  String get offline => 'Hors ligne';
  String get ordersTitle => 'Mes interventions';
  String get ordersAvailableOffline => 'Tournée disponible hors ligne';
  String get connectionUnavailable => 'Connexion indisponible';
  String get ordersSynced => 'Tournée synchronisée';
  String get ordersRefreshFailed => 'Actualisation impossible';
  String get ordersCacheAvailable =>
      'Les données téléchargées restent disponibles.';
  String get orderFilterAll => 'Toutes';
  String get orderFilterPending => 'À traiter';
  String get orderFilterSent => 'Synchronisées';
  String get ordersRefreshing => 'Actualisation de la tournée';
  String get ordersRefreshingDetail =>
      'Récupération des ordres de travail assignés';
  String get ordersRefreshingSemantics =>
      'Actualisation de la tournée en cours';
  String get noOrders => 'Aucun OT téléchargé';
  String get noFilteredOrders => 'Aucune intervention dans cette vue';
  String get connectToLoadOrders =>
      'Connectez-vous pour récupérer les ordres de travail assignés.';
  String get syncToLoadOrders =>
      'Synchronisez pour récupérer les ordres de travail assignés.';
  String interventions(int count) =>
      '$count ${count == 1 ? 'intervention' : 'interventions'}';
  String get orderReportNeeded => 'Rapport à rédiger';
  String get orderReportPending => 'Brouillon · à synchroniser';
  String get orderReportBlocked => 'Rapport à vérifier';
  String orderStatus(String status) => switch (status) {
    'PLANNED' => 'Planifié',
    'IN_PROGRESS' => 'En cours',
    _ => 'En attente de pièce',
  };
  String orderPriority(String priority) =>
      'Priorité\u00a0: ${switch (priority) {
        'LOW' => 'Basse',
        'NORMAL' => 'Normale',
        'HIGH' => 'Haute',
        _ => 'Critique',
      }}';
  String orderDue(DateTime date) =>
      'Échéance le ${day(date).toLowerCase()} à ${time(date)}';

  String get scanTitle => 'Scanner un équipement';
  String get scanOrCode => 'ou code\u00a0:';
  String get machineCode => 'Code de la machine';
  String get machineSearch => 'Rechercher';
  String get machineNotDownloaded => 'Équipement non téléchargé';
  String machineNotDownloadedDetail({required bool online}) => online
      ? 'Synchronisez votre tournée, puis réessayez.'
      : 'Connectez-vous pour l’obtenir.';
  String get qrUnknown => 'QR non reconnu';
  String get qrUnknownDetail =>
      'Ce code ne correspond pas à une machine Siyana.';
  String get cameraStarting => 'Démarrage de la caméra';
  String get cameraDenied => 'Accès à la caméra refusé';
  String get cameraDeniedDetail =>
      'Saisissez le code de la machine ou autorisez la caméra dans les réglages d’Android.';
  String get cameraUnavailable => 'Caméra indisponible';
  String get cameraUnavailableDetail => 'Saisissez le code de la machine.';
  String get machineCardTitle => 'Fiche équipement';
  String get backToScan => 'Retour au scan';
  String get machineModel => 'Modèle';
  String get machineSerial => 'Numéro de série';
  String get machineLocation => 'Emplacement';
  String get notProvided => 'Non renseigné';
  String get machineDownloaded =>
      'Fiche téléchargée lors de la dernière synchronisation.';
  String machineCriticality(String criticality) =>
      'Criticité\u00a0: ${switch (criticality) {
        'HIGH' => 'Haute',
        'MEDIUM' => 'Moyenne',
        _ => 'Faible',
      }}';
  String machineState(String state) =>
      state == 'IN_SERVICE' ? 'En service' : 'Hors service';

  String get sync => 'Synchroniser';
  String get syncTitle => 'Synchronisation';
  String get syncSubtitle => 'Rapports et opérations';
  String get noConnection => 'Pas de connexion';
  String get queueKept => 'Les envois sont conservés sur cet appareil.';
  String get syncReady => 'Prêt pour la synchronisation';
  String get refreshReady => 'Vous pouvez actualiser votre tournée.';
  String get uploadReady => 'Les rapports en attente peuvent être envoyés.';
  String get syncing => 'Synchronisation en cours';
  String get syncReadOnly => 'Vous pouvez continuer à consulter vos ordres.';
  String get syncCompleted => 'Synchronisation terminée';
  String get syncBlocked => 'Certains rapports sont à vérifier.';
  String get syncUpToDate => 'Votre tournée est à jour.';
  String get syncFailed => 'Échec de la synchronisation';
  String get syncFailedDetail =>
      'Les données locales sont conservées. Vérifiez le réseau puis réessayez.';
  String get latestSync => 'Dernière synchronisation';
  String get latestSuccess => 'Dernière réussite';
  String get noSyncYet => 'Aucune synchronisation enregistrée';
  String get emptyQueue => 'Aucun rapport enregistré sur cet appareil.';
  String get retrySync => 'Réessayer la synchronisation';
  String get awaiting => 'En attente';
  String get acknowledged => 'Accusé de réception reçu';
  String get sendBlocked => 'Envoi bloqué · saisie conservée';
  String get draftRecorded => 'Brouillon enregistré';
  String get reportRecorded => 'Rapport enregistré';
  String get pendingUpload => 'À synchroniser';
  String get reportSynced => 'Synchronisé';
  String get reportFrozen => 'En attente de confirmation';
  String get reportBlocked => 'À vérifier';
  String get reportDraft => 'Brouillon local';
  String get reportNew => 'Nouveau rapport';
  String queueSummary(int pending, int blocked) =>
      '$pending en attente · $blocked à vérifier';
  String reportForOrder(String? orderName) =>
      orderName == null ? 'Rapport' : 'Rapport · $orderName';

  String get accountSubtitle => 'Accès et données locales';
  String get activeSession => 'Session active';
  String get thisDevice => 'Cet appareil';
  String get downloadedData => 'Données téléchargées';
  String get waitingForDownload => 'En attente du téléchargement';
  String get pendingUploads => 'Envois en attente';
  String get keepDrafts => 'Conserver les brouillons sur cet appareil';
  String downloadedOrderCount(int count) =>
      '$count ${count == 1 ? 'ordre' : 'ordres'}';
  String unsentReports(int count) => count == 1
      ? '1 rapport non synchronisé'
      : '$count rapports non synchronisés';
  String get back => 'Retour';
  String get signOutTitle => 'Se déconnecter ?';
  String get signingOut => 'Déconnexion';
  String get operationsPending => 'Des opérations sont en attente';
  String get outboxUnknown => 'État des envois inconnu';
  String get unreadOutboxWarning =>
      'Des rapports peuvent être en attente. Ils restent sur cet appareil après la déconnexion.';
  String retainedReports(int count) => count == 1
      ? '1 rapport est conservé dans l’espace de ce compte sur cet appareil.'
      : '$count rapports sont conservés dans l’espace de ce compte sur cet appareil.';
  String get accountOnly => 'Accès réservé au compte';
  String get draftsAfterSignIn =>
      'Les brouillons seront accessibles après une nouvelle connexion avec ce compte.';
  String get staySignedIn => 'Rester connecté';
  String get keepDraftsAndSignOut => 'Conserver les brouillons et quitter';

  String get reportTitle => 'Rapport d’intervention';
  String get diagnosis => 'Diagnostic';
  String get actions => 'Actions réalisées';
  String get legacyNote => 'Note d’intervention';
  String get workReport => 'Diagnostic et actions';
  String get localReportCopy => 'Saisie conservée sur cet appareil';
  String get serverReportCopy => 'Version du serveur';
  String get noServerReport => 'Aucun rapport du serveur en cache.';
  String get reportFieldEmpty => 'Non renseigné';
  String get reportTextTooLong =>
      'Texte trop long : certains caractères, comme les émojis, comptent '
      'double ou plus. Raccourcissez-le pour l’enregistrer.';
  String get reportRequiresStartedOrder =>
      'Démarrez l’OT pour modifier le rapport.';
  String get workTimes => 'Temps de travail';
  String get backToReport => 'Retour au rapport';
  String get noWorkTimes => 'Aucun temps enregistré.';
  String get addWorkTime => 'Ajouter un temps';
  String get editWorkTime => 'Modifier le temps';
  String get workTimeDate => 'Date de début';
  String get workTimeStart => 'Heure de début';
  String get workTimeDuration => 'Durée en minutes';
  String workTimeMinutes(int minutes) => '$minutes min';
  String get workTimeInvalidDuration =>
      'Saisissez un nombre entier de minutes entre 0 et 2 147 483 647.';
  String get workTimeInvalidStart =>
      'Choisissez une date et une heure valides.';
  String workTimeOverlap(String line, String? orderName) =>
      'Ce temps chevauche celui du $line'
      '${orderName == null ? '' : ' ($orderName)'}.';
  String get keptInput => 'Saisie conservée';
  String workTimeRefusal(String? code) => switch (code) {
    'TIME_ENTRY_OVERLAP' => 'Ce temps chevauche un autre temps enregistré.',
    'REPORT_NOT_ALLOWED' => _orderNotActive,
    _ => 'Le serveur a refusé ce temps. La saisie est conservée.',
  };
  String reportRefusal(String? code) => switch (code) {
    'VERSION_CONFLICT' =>
      'Le rapport a changé sur le serveur. La saisie est conservée.',
    'REPORT_NOT_ALLOWED' => '$_orderNotActive La saisie est conservée.',
    _ => 'Le serveur a refusé ce rapport. La saisie est conservée.',
  };
  static const _orderNotActive =
      'L’OT n’est ni en cours ni en attente de pièce.';
  String workTimeForOrder(String? orderName) =>
      orderName == null ? workTimes : '$workTimes · $orderName';
  String get cancel => 'Annuler';
  String get backToTour => 'Retour à la tournée';
  String get viewPendingUploads => 'Voir les envois en attente';
  String get sentReportTitle => 'Rapport synchronisé';
  String get receivedReport => 'Rapport reçu';
  String get receivedReportDetail =>
      'Le serveur a confirmé la réception du rapport.';
  String get savedLocally => 'Terminé localement';
  String get savedLocallyDetail => 'Rapport enregistré sur cet appareil.';
  String get uploadPending => 'Transmission en attente';
  String get savedAwaitingSync =>
      'Le rapport sera envoyé à la prochaine synchronisation.';
  String get leaveReport => 'Quitter le rapport ?';
  String get lastDraftKept => 'Le dernier brouillon enregistré sera conservé.';
  String get continueEditing => 'Continuer la saisie';
  String get leaveWithoutSaving => 'Quitter sans enregistrer';

  String get today => 'Aujourd’hui';

  String latestSyncAt(DateTime date, DateTime now) {
    final timeLabel = 'à ${time(date)}';
    final value = _isSameDay(date, now)
        ? timeLabel
        : 'le ${day(date).toLowerCase()} $timeLabel';
    return '$latestSync $value.';
  }

  String latestTourAt(DateTime date, DateTime now) =>
      'Dernière tournée téléchargée · ${syncTime(date, now)}';

  String syncTime(DateTime date, DateTime now) =>
      '${_isSameDay(date, now) ? today : day(date)} · ${time(date)}';

  String time(DateTime date) =>
      '${_twoDigits(date.hour)}\u00a0h\u00a0${_twoDigits(date.minute)}';

  String day(DateTime date) =>
      '${_weekdays[date.weekday - 1]} ${date.day} ${_months[date.month - 1]}';

  bool _isSameDay(DateTime date, DateTime now) =>
      date.year == now.year && date.month == now.month && date.day == now.day;

  String _twoDigits(int value) => value.toString().padLeft(2, '0');

  static const _weekdays = [
    'Lundi',
    'Mardi',
    'Mercredi',
    'Jeudi',
    'Vendredi',
    'Samedi',
    'Dimanche',
  ];

  static const _months = [
    'janvier',
    'février',
    'mars',
    'avril',
    'mai',
    'juin',
    'juillet',
    'août',
    'septembre',
    'octobre',
    'novembre',
    'décembre',
  ];
}

class _ReportLocalizationsDelegate
    extends LocalizationsDelegate<ReportLocalizations> {
  const _ReportLocalizationsDelegate();

  @override
  bool isSupported(Locale locale) =>
      ReportLocalizations.supportedLocales.contains(locale);

  @override
  Future<ReportLocalizations> load(Locale locale) =>
      SynchronousFuture(const ReportLocalizations());

  @override
  bool shouldReload(_ReportLocalizationsDelegate old) => false;
}
